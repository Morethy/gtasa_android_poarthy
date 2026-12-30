// In-game cheat menu, driven by GameActivity's overlay.
//
// The activity sends commands through PortCheatCommand; the game thread acts
// on them once a frame in PortCheatTick, which MessageLoop calls even while
// the game is paused. The game is never paused by the menu itself.
//
// The launcher switch is the only way to turn the menu on. While it is off,
// PortCheatTick returns after one atomic read and every command is ignored.

#include "Core/World.h"
#include "Core/player.h"
#include "Core/Timer.h"
#include "Core/Clock.h"
#include "Core/Game.h"
#include "Core/Pools.h"
#include "Core/Stats.h"
#include "Core/Wanted.h"
#include "Core/Camera.h"
#include "Core/ModelIndices.h"
#include "Control/script.h"
#include "Control/gamelogic.h"
#include "Control/cheat.h"
#include "Control/carctrl.h"
#include "Control/pickups.h"
#include "ModelInfo/ModelInfo.h"
#include "ModelInfo/VehicleModelInfo.h"
#include "Renderer/Streaming.h"
#include "Renderer/weather.h"
#include "Peds/Ped.h"
#include "Peds/PlayerPed.h"
#include "Peds/PedIntelligence.h"
#include "Peds/population.h"
#include "Vehicles/Vehicle.h"
#include "Vehicles/Automobile.h"
#include "Vehicles/Bike.h"
#include "Vehicles/Bmx.h"
#include "Vehicles/Boat.h"
#include "Vehicles/Heli.h"
#include "Vehicles/MonsterTruck.h"
#include "Vehicles/Planes.h"
#include "Vehicles/QuadBike.h"
#include "Vehicles/Trailer.h"
#include "Weapons/Weapon.h"
#include "Weapons/WeaponInfo.h"
#include "Weapons/explosion.h"
#include "Collision/ColPoint.h"
#include "Event/Events.h"
#include "Task/TaskJumpFall.h"
#include "Task/TaskTypes.h"
#include "FrontEnd/Frontend.h"
#include "FrontEnd/Radar.h"
#include "Animation/CutsceneMgr.h"
#include "Core/ModelIds.h"
#include "Core/Physical.h"
#include "win/GameState.h"

#include <math.h>
#include <pthread.h>

#if defined(__ANDROID__)
#include <SDL_system.h>
#endif

// osw_linux.cpp's main-loop state (win/GameState.h's values).
extern uint32 gGameState;

// SDLActivity's COMMAND_USER is 0x8000; the pad uses +1 and the mission
// dialog +2, so the cheat state uses +3 and +4.
#define PORT_MESSAGE_CHEAT_STATE 0x8003
#define PORT_MESSAGE_CHEAT_STATE2 0x8004

// Commands from GameActivity's overlay. Keep in step with CheatMenu.java.
enum
{
    CHEAT_CMD_TOGGLE_GOD = 1,
    CHEAT_CMD_TOGGLE_NEVER_WANTED = 2,
    CHEAT_CMD_TOGGLE_SPRINT = 3,
    CHEAT_CMD_MAX_HEALTH = 4,
    CHEAT_CMD_ADD_MONEY = 5,
    CHEAT_CMD_CLEAR_WANTED = 6,
    CHEAT_CMD_JETPACK = 7,
    CHEAT_CMD_TOGGLE_INF_AMMO = 8,
    CHEAT_CMD_GIVE_WEAPON = 9,
    CHEAT_CMD_GIVE_ALL_WEAPONS = 10,
    CHEAT_CMD_SPAWN_VEHICLE = 11,
    CHEAT_CMD_SET_VEHICLE_COLOR = 12,
    CHEAT_CMD_REPAIR_VEHICLE = 13,
    CHEAT_CMD_TOGGLE_UNBREAKABLE = 14,
    CHEAT_CMD_SET_WEATHER = 15,
    CHEAT_CMD_SET_HOUR = 16,
    CHEAT_CMD_RESET_ALL = 17,
    CHEAT_CMD_SET_WANTED = 18,
    CHEAT_CMD_TOGGLE_WANTED_LOCK = 19,
    CHEAT_CMD_TOGGLE_HEALTH_CAP = 20,
    CHEAT_CMD_TOGGLE_SUPER_PUNCH = 21,
    CHEAT_CMD_TOGGLE_NO_FALL_DROWN = 22,
    CHEAT_CMD_SET_RUN_SPEED = 23,
    CHEAT_CMD_TOGGLE_FREEZE = 24,
    CHEAT_CMD_FLIP_VEHICLE = 25,
    CHEAT_CMD_SPEED_BOOST = 26,
    CHEAT_CMD_HYDRAULIC_JUMP = 27,
    CHEAT_CMD_TOGGLE_FLY_CARS = 28,
    CHEAT_CMD_TOGGLE_LOCK_DOORS = 29,
    CHEAT_CMD_DELETE_SPAWNED_VEHICLE = 30,
    CHEAT_CMD_MAX_WEAPON_SKILL = 31,
    CHEAT_CMD_TOGGLE_NO_RELOAD = 32,
    CHEAT_CMD_TOGGLE_EXPLOSIVE_BULLETS = 33,
    CHEAT_CMD_TOGGLE_RAPID_FIRE = 34,
    CHEAT_CMD_GIVE_STARTER_KIT = 35,
    CHEAT_CMD_GIVE_FULL_KIT = 36,
    CHEAT_CMD_SET_PED_DENSITY = 37,
    CHEAT_CMD_SET_TRAFFIC_DENSITY = 38,
    CHEAT_CMD_TOGGLE_RIOT = 39,
    CHEAT_CMD_CLEAR_TRAFFIC = 40,
    CHEAT_CMD_SET_TIME_SPEED = 41,
    CHEAT_CMD_SHOW_ALL_MAP_ICONS = 42,
    CHEAT_CMD_SPAWN_HEALTH_PICKUP = 43
};

// Results packed into bits 8..11 of the first state message.
enum
{
    CHEAT_RESULT_NONE = 0,
    CHEAT_RESULT_OK = 1,
    CHEAT_RESULT_NO_VEHICLE = 2,
    CHEAT_RESULT_SPAWN_FAILED = 3,
    CHEAT_RESULT_UNAVAILABLE = 4,
    CHEAT_RESULT_LEAVE_VEHICLE = 5,
    CHEAT_RESULT_DISABLED = 6
};

#define CHEAT_QUEUE_SIZE 32
#define CHEAT_QUEUE_MASK (CHEAT_QUEUE_SIZE - 1)
#define CHEAT_MONEY_ADD 100000
#define CHEAT_VEHICLES_LIMIT 50
#define CHEAT_VEHICLE_GAP 2.0f
#define CHEAT_HEALTH_CAP 200
#define CHEAT_NORMAL_HEALTH 100

namespace
{
struct CheatRequest
{
    int command;
    int arg;
};

// Set by GameActivity (launcher switch), read by the game thread.
volatile int s_enabled;

// Written by the game thread, read by the UI thread only through the state messages.
struct CheatState
{
    bool god;
    bool neverWanted;
    bool infiniteSprint;
    bool infiniteAmmo;
    bool unbreakable;
    int weatherMode;  // 0 auto, 1 extra sunny, 2 sunny, 3 cloudy, 4 rain, 5 storm, 6 foggy, 7 sandstorm
    int result;

    CVehicle *unbreakableVehicle;
    bool savedCanBeDamaged;
    bool savedIgnoresExplosions;
    bool savedTyresDontBurst;
    bool savedPetrolTankWeak;

    bool wantedLock;
    int wantedLevel;
    bool healthUp;
    bool superPunch;
    bool noFallDrown;
    bool savedDrowns;
    float airHealth;
    int runSpeed;  // 0 normal, 1 fast, 2 very fast
    bool freeze;
    CVector freezePos;
    CVehicle *freezeVehicle;
    bool freezeHasPos;

    bool flyCars;
    bool lockDoors;
    CVehicle *lockedVehicle;
    eCarLockState savedLockState;
    CVehicle *spawnedVehicle;

    bool noReload;
    bool explosiveBullets;
    bool rapidFire;
    int lastWeapon;
    int lastClip;

    bool riot;
    int pedDensity;      // 0 off, 1 low, 2 normal, 3 high
    int trafficDensity;  // 0 off, 1 low, 2 normal, 3 high
    int timeSpeed;       // 0 half, 1 normal, 2 double

    int lastPacked;
    int lastPacked2;
    bool sentOnce;

    CheatState()
        : god(false), neverWanted(false), infiniteSprint(false), infiniteAmmo(false), unbreakable(false), weatherMode(0),
          result(CHEAT_RESULT_NONE), unbreakableVehicle(NULL), savedCanBeDamaged(true), savedIgnoresExplosions(false),
          savedTyresDontBurst(false), savedPetrolTankWeak(true), wantedLock(false), wantedLevel(0), healthUp(false),
          superPunch(false), noFallDrown(false), savedDrowns(true), airHealth(0.0f), runSpeed(0), freeze(false),
          freezePos(0.0f, 0.0f, 0.0f), freezeVehicle(NULL), freezeHasPos(false), flyCars(false), lockDoors(false),
          lockedVehicle(NULL), savedLockState(CARLOCK_UNLOCKED), spawnedVehicle(NULL), noReload(false),
          explosiveBullets(false), rapidFire(false), lastWeapon(0), lastClip(0), riot(false), pedDensity(2),
          trafficDensity(2), timeSpeed(1), lastPacked(0), lastPacked2(0), sentOnce(false)
    {
    }
};

// One gtasa_main run's cheat data. osw_linux.cpp creates it at run start and
// frees it at run end; s_run is NULL outside a run.
struct CheatRun
{
    CheatRequest queue[CHEAT_QUEUE_SIZE];
    volatile unsigned int queueHead;  // game thread reads here
    volatile unsigned int queueTail;  // UI thread writes here
    bool wasEnabled;
    CheatState state;

    CheatRun() : queueHead(0), queueTail(0), wasEnabled(false)
    {
    }
};

pthread_mutex_t s_runMutex = PTHREAD_MUTEX_INITIALIZER;
CheatRun *s_run;  // guarded by s_runMutex off the game thread

// Spawn choices, fixed so a request cannot load an arbitrary model.
const int s_spawnModels[] = {
    // Sports
    MODEL_INFERNUS, MODEL_CHEETAH, MODEL_BANSHEE, MODEL_TURISMO, MODEL_BULLET, MODEL_SUPERGT, MODEL_ELEGY, MODEL_SULTAN,
    // Sedans
    MODEL_ADMIRAL, MODEL_BUFFALO, MODEL_ESPERANT, MODEL_MERIT, MODEL_PREMIER, MODEL_SENTINEL, MODEL_STRETCH, MODEL_TAXI,
    // Off-road
    MODEL_BANDITO, MODEL_BFINJECT, MODEL_MONSTER, MODEL_QUAD, MODEL_SANDKING, MODEL_HUNTLEY, MODEL_RANCHER, MODEL_MESA,
    // Bikes
    MODEL_FAGGIO, MODEL_NRG500, MODEL_PCJ600, MODEL_SANCHEZ, MODEL_FREEWAY, MODEL_WAYFARER, MODEL_MTBIKE, MODEL_BMX,
    // Air and sea
    MODEL_HYDRA, MODEL_HUNTER, MODEL_MAVERICK, MODEL_DODO, MODEL_STUNT, MODEL_JETMAX, MODEL_SQUALO, MODEL_VORTEX};

const int s_giveWeapons[] = {WEAPONTYPE_DESERT_EAGLE, WEAPONTYPE_SHOTGUN, WEAPONTYPE_MP5,
                             WEAPONTYPE_AK47,         WEAPONTYPE_M4,     WEAPONTYPE_SNIPERRIFLE,
                             WEAPONTYPE_ROCKETLAUNCHER, WEAPONTYPE_MINIGUN};

const int s_starterKit[] = {WEAPONTYPE_PISTOL, WEAPONTYPE_SHOTGUN, WEAPONTYPE_MP5, WEAPONTYPE_AK47};

const float s_densityFactors[4] = {0.0f, 0.5f, 1.0f, 2.0f};
const float s_timeScales[3] = {0.5f, 1.0f, 2.0f};
const float s_runMultipliers[3] = {1.0f, 1.25f, 1.5f};

struct ColorSwatch
{
    unsigned char red;
    unsigned char green;
    unsigned char blue;
};

const ColorSwatch s_swatches[] = {
    {245, 245, 245},  // White
    {20, 20, 20},     // Black
    {130, 130, 130},  // Grey
    {200, 35, 35},    // Red
    {230, 120, 25},   // Orange
    {235, 205, 45},   // Yellow
    {45, 160, 70},    // Green
    {35, 90, 200},    // Blue
    {125, 60, 175}    // Purple
};

bool ContainsModel(const int *models, int count, int model)
{
    for (int i = 0; i < count; i++)
    {
        if (models[i] == model)
            return true;
    }
    return false;
}

void SendState(int value)
{
#if defined(__ANDROID__)
    SDL_AndroidSendMessage(PORT_MESSAGE_CHEAT_STATE, value);
#else
    (void)value;
#endif
}

void SendState2(int value)
{
#if defined(__ANDROID__)
    SDL_AndroidSendMessage(PORT_MESSAGE_CHEAT_STATE2, value);
#else
    (void)value;
#endif
}

bool IsPlayingNow()
{
    if (gGameState != GS_PLAYING_GAME)
        return false;
    if (CGameLogic::GameState != CGameLogic::GAMESTATE_PLAYING)
        return false;
    if (FrontEndMenuManager.m_field5c)
        return false;
    if (CCutsceneMgr::IsCutsceneRunning())
        return false;
    if (CWorld::Players[CWorld::PlayerInFocus].PlayerState != CPlayerInfo::PLAYERSTATE_PLAYING)
        return false;
    return FindPlayerPed() != NULL;
}

void SetGameCheat(uint32 cheat, bool on)
{
    if (CCheat::IsCheatActive(cheat) == on)
        return;
    if (on)
        CCheat::ActivateCheat(cheat);
    else
        CCheat::ClearCheat(cheat);
}

void RestoreUnbreakable()
{
    CVehicle *vehicle = s_run->state.unbreakableVehicle;
    s_run->state.unbreakableVehicle = NULL;
    if (!vehicle || !IsVehiclePointerValid(vehicle))
        return;

    vehicle->SetCanBeDamaged(s_run->state.savedCanBeDamaged);
    vehicle->SetIgnoresExplosions(s_run->state.savedIgnoresExplosions);
    vehicle->m_nVehicleFlags.bTyresDontBurst = s_run->state.savedTyresDontBurst;
    vehicle->m_nVehicleFlags.bPetrolTankIsWeakPoint = s_run->state.savedPetrolTankWeak;
}

void ApplyUnbreakable(CVehicle *vehicle)
{
    if (!vehicle || vehicle == s_run->state.unbreakableVehicle)
        return;

    RestoreUnbreakable();
    s_run->state.unbreakableVehicle = vehicle;
    s_run->state.savedCanBeDamaged = vehicle->m_nVehicleFlags.bCanBeDamaged != 0;
    s_run->state.savedIgnoresExplosions = vehicle->GetIgnoresExplosions();
    s_run->state.savedTyresDontBurst = vehicle->m_nVehicleFlags.bTyresDontBurst != 0;
    s_run->state.savedPetrolTankWeak = vehicle->m_nVehicleFlags.bPetrolTankIsWeakPoint != 0;

    vehicle->SetCanBeDamaged(false);
    vehicle->SetIgnoresExplosions(true);
    vehicle->m_nVehicleFlags.bTyresDontBurst = true;
    vehicle->m_nVehicleFlags.bPetrolTankIsWeakPoint = false;
}

void RestoreLockedDoors()
{
    CVehicle *vehicle = s_run->state.lockedVehicle;
    s_run->state.lockedVehicle = NULL;
    if (!vehicle || !IsVehiclePointerValid(vehicle))
        return;

    vehicle->SetCarDoorLocks(s_run->state.savedLockState);
}

void ApplyLockedDoors(CVehicle *vehicle)
{
    if (!vehicle || vehicle == s_run->state.lockedVehicle)
        return;

    RestoreLockedDoors();
    s_run->state.lockedVehicle = vehicle;
    s_run->state.savedLockState = vehicle->m_eDoorLockState;
    vehicle->SetCarDoorLocks(CARLOCK_LOCKED);
}

void KeepHealthCap()
{
    CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
    if (s_run->state.healthUp)
    {
        info.MaxHealth = CHEAT_HEALTH_CAP;
        info.MaxArmour = CHEAT_HEALTH_CAP;
    }
}

void SetHealthCap(bool on, CPlayerPed *ped)
{
    CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
    if (on)
    {
        info.MaxHealth = CHEAT_HEALTH_CAP;
        info.MaxArmour = CHEAT_HEALTH_CAP;
        if (ped)
        {
            ped->m_nHealth = (float)CHEAT_HEALTH_CAP;
            ped->m_nArmour = (float)CHEAT_HEALTH_CAP;
        }
    }
    else
    {
        info.MaxHealth = CHEAT_NORMAL_HEALTH;
        info.MaxArmour = CHEAT_NORMAL_HEALTH;
        if (ped)
        {
            if (ped->m_nHealth > (float)CHEAT_NORMAL_HEALTH)
                ped->m_nHealth = (float)CHEAT_NORMAL_HEALTH;
            if (ped->m_nArmour > (float)CHEAT_NORMAL_HEALTH)
                ped->m_nArmour = (float)CHEAT_NORMAL_HEALTH;
        }
    }
}

void FillAmmo(CPlayerPed *ped)
{
    for (int slot = 0; slot < NUM_WEAPON_SLOTS; slot++)
    {
        CWeapon &weapon = ped->m_WeaponSlots[slot];
        if (weapon.m_eWeaponType == WEAPONTYPE_UNARMED)
            continue;

        weapon.m_nAmmoTotal = WEAPON_MAX_AMMO;
        CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(weapon.m_eWeaponType, WEAPONSKILL_STD);
        if (info)
        {
            int clip = info->GetWeaponAmmo();
            if (clip > 0)
                weapon.m_nAmmoInClip = clip;
        }
    }
}

void GiveCheatWeapon(CPlayerPed *ped, eWeaponType type)
{
    CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(type, WEAPONSKILL_STD);
    if (!ped || !info)
        return;

    int model = info->GetModelId();
    if (model > 0)
    {
        CStreaming::RequestModel(model, STRFLAG_DONTDELETE);
        CStreaming::LoadAllRequestedModels(false);
    }

    unsigned int ammo = 500;
    if (type == WEAPONTYPE_ROCKETLAUNCHER)
        ammo = 200;
    else if (type == WEAPONTYPE_MINIGUN)
        ammo = 5000;
    ped->GiveWeapon(type, ammo, true);

    if (model > 0)
        CStreaming::SetModelIsDeletable(model);
}

CVehicle *SpawnCheatVehicle(int modelId)
{
    CPlayerPed *ped = FindPlayerPed();
    if (!ped)
        return NULL;

    if (CGame::currArea != AREA_MAIN_MAP || ped->GetAreaCode() != AREA_MAIN_MAP)
        return NULL;

    if (CPools::GetVehiclePool().GetNoOfUsedSpaces() >= CHEAT_VEHICLES_LIMIT)
        return NULL;

    if (!CModelInfo::GetModelInfo(modelId))
        return NULL;

    unsigned int flags = CStreaming::GetModelFlags(modelId);
    CStreaming::RequestModel(modelId, STRFLAG_DONTDELETE);
    CStreaming::LoadAllRequestedModels(false);
    if (!CStreaming::HasModelLoaded(modelId))
        return NULL;

    if (!(flags & STRFLAG_DONTDELETE))
    {
        CStreaming::SetModelIsDeletable(modelId);
        CStreaming::SetModelTxdIsDeletable(modelId);
    }

    CVehicle *newVehicle = NULL;
    CVehicleModelInfo *modelInfo = (CVehicleModelInfo *)CModelInfo::GetModelInfo(modelId);
    switch (modelInfo->GetVehicleClass())
    {
    case VEHICLE_TYPE_MONSTERTRUCK:
        newVehicle = new CMonsterTruck(modelId, RANDOM_VEHICLE);
        break;
    case VEHICLE_TYPE_QUADBIKE:
        newVehicle = new CQuadBike(modelId, RANDOM_VEHICLE);
        break;
    case VEHICLE_TYPE_HELI:
        newVehicle = new CHeli(modelId, RANDOM_VEHICLE);
        break;
    case VEHICLE_TYPE_PLANE:
        newVehicle = new CPlane(modelId, RANDOM_VEHICLE);
        break;
    case VEHICLE_TYPE_BIKE:
        newVehicle = new CBike(modelId, RANDOM_VEHICLE);
        ((CBike *)newVehicle)->m_nBikeFlags.bOnSideStand = true;
        break;
    case VEHICLE_TYPE_BMX:
        newVehicle = new CBmx(modelId, RANDOM_VEHICLE);
        ((CBmx *)newVehicle)->m_nBikeFlags.bOnSideStand = true;
        break;
    case VEHICLE_TYPE_TRAILER:
        newVehicle = new CTrailer(modelId, RANDOM_VEHICLE);
        break;
    case VEHICLE_TYPE_BOAT:
        newVehicle = new CBoat(modelId, RANDOM_VEHICLE);
        break;
    default:
        newVehicle = new CAutomobile(modelId, RANDOM_VEHICLE, true);
        break;
    }

    if (!newVehicle)
        return NULL;

    float vehicleRadius = CModelInfo::GetColModel(newVehicle->GetModelIndex()).GetBoundRadius();
    CVehicle *current = FindPlayerVehicle(0);
    CVector spawnPos;
    float heading;

    if (current)
    {
        CVector forward = current->GetMatrix().GetForward();
        float length = sqrtf(forward.x * forward.x + forward.y * forward.y + forward.z * forward.z);
        if (length < 0.01f)
        {
            forward = CVector(0.0f, 1.0f, 0.0f);
            length = 1.0f;
        }
        forward.x /= length;
        forward.y /= length;
        forward.z /= length;

        float currentRadius = CModelInfo::GetColModel(current->GetModelIndex()).GetBoundRadius();
        spawnPos = current->GetPosition();
        spawnPos += forward * (currentRadius + vehicleRadius + CHEAT_VEHICLE_GAP);
        heading = current->GetHeading();
    }
    else
    {
        spawnPos = ped->GetPosition();
        spawnPos += ped->GetMatrix().GetForward() * (vehicleRadius + CHEAT_VEHICLE_GAP);
        heading = ped->m_fCurrentHeading + HALFPI;
    }

    newVehicle->SetPosition(spawnPos);
    newVehicle->SetOrientation(0.0f, 0.0f, heading);
    newVehicle->SetStatus(STATUS_ABANDONED);
    newVehicle->SetCarDoorLocks(CARLOCK_UNLOCKED);
    CWorld::Add(newVehicle);
    CTheScripts::ClearSpaceForMissionEntity(spawnPos, newVehicle);

    if (newVehicle->GetBaseVehicleType() == VEHICLE_TYPE_BIKE)
        ((CBike *)newVehicle)->PlaceOnRoadProperly();
    else if (newVehicle->GetBaseVehicleType() != VEHICLE_TYPE_BOAT)
        ((CAutomobile *)newVehicle)->PlaceOnRoadProperly();

    s_run->state.spawnedVehicle = newVehicle;
    return newVehicle;
}

void SetVehicleColor(CVehicle *vehicle, int swatch)
{
    if (!vehicle || swatch < 0 || swatch >= (int)(sizeof(s_swatches) / sizeof(s_swatches[0])))
        return;

    const ColorSwatch &target = s_swatches[swatch];
    int bestIndex = 0;
    int bestDistance = 0x7FFFFFFF;
    for (int i = 0; i < NUM_VEHICLE_COLOURS; i++)
    {
        RwRGBA &color = CVehicleModelInfo::GetVehicleColour(i);
        int dr = (int)color.red - (int)target.red;
        int dg = (int)color.green - (int)target.green;
        int db = (int)color.blue - (int)target.blue;
        int distance = dr * dr + dg * dg + db * db;
        if (distance < bestDistance)
        {
            bestDistance = distance;
            bestIndex = i;
        }
    }

    vehicle->m_colour1 = (uint8)bestIndex;
    vehicle->m_colour2 = (uint8)bestIndex;
    vehicle->m_nVehicleFlags.bDontSetColourWhenRemapping = false;
}

void FlipVehicle(CVehicle *vehicle)
{
    if (!vehicle)
        return;

    CVector position = vehicle->GetPosition();
    float heading = vehicle->GetHeading();
    vehicle->SetOrientation(0.0f, 0.0f, heading);
    position.z += 0.5f;
    vehicle->SetPosition(position);
    vehicle->SetMoveSpeed(0.0f, 0.0f, 0.0f);
    vehicle->SetTurnSpeed(0.0f, 0.0f, 0.0f);

    int type = vehicle->GetBaseVehicleType();
    if (type == VEHICLE_TYPE_BIKE)
        ((CBike *)vehicle)->PlaceOnRoadProperly();
    else if (type == VEHICLE_TYPE_CAR || type == VEHICLE_TYPE_QUADBIKE || type == VEHICLE_TYPE_MONSTERTRUCK)
        ((CAutomobile *)vehicle)->PlaceOnRoadProperly();
}

void BoostVehicle(CVehicle *vehicle)
{
    if (!vehicle)
        return;

    CVector forward = vehicle->GetMatrix().GetForward();
    forward.z = 0.0f;
    float length = sqrtf(forward.x * forward.x + forward.y * forward.y);
    if (length < 0.01f)
        return;
    forward.x /= length;
    forward.y /= length;

    float speed = sqrtf(vehicle->m_vecMoveSpeed.x * vehicle->m_vecMoveSpeed.x +
                        vehicle->m_vecMoveSpeed.y * vehicle->m_vecMoveSpeed.y);
    if (speed < 50.0f)
    {
        vehicle->m_vecMoveSpeed.x += forward.x * 8.0f;
        vehicle->m_vecMoveSpeed.y += forward.y * 8.0f;
    }
}

void ClearTraffic(CVehicle *playerVehicle)
{
    CVehiclePool &pool = CPools::GetVehiclePool();
    int i = pool.GetSize();
    while (i--)
    {
        CVehicle *vehicle = pool.GetSlot(i);
        if (!vehicle || vehicle == playerVehicle || vehicle->m_nVehicleFlags.bIsLocked || !vehicle->CanBeDeleted())
            continue;
        CWorld::Remove(vehicle);
        delete vehicle;
    }
}

void DeleteSpawnedVehicle(CVehicle *playerVehicle)
{
    CVehicle *vehicle = s_run->state.spawnedVehicle;
    if (vehicle && !IsVehiclePointerValid(vehicle))
    {
        s_run->state.spawnedVehicle = NULL;
        vehicle = NULL;
    }
    if (!vehicle || vehicle == playerVehicle || !vehicle->CanBeDeleted())
        return;

    CWorld::Remove(vehicle);
    delete vehicle;
    s_run->state.spawnedVehicle = NULL;
}

bool SpawnHealthPickup(CPlayerPed *ped)
{
    if (!ped)
        return false;

    CVector position = ped->GetPosition();
    CVector forward = ped->GetMatrix().GetForward();
    position.x += forward.x * 1.5f;
    position.y += forward.y * 1.5f;
    position.z = CWorld::FindGroundZFor3DCoord(position.x, position.y, position.z + 1.0f, NULL, NULL) + 0.2f;
    return CPickups::GenerateNewOne(position, MI_PICKUP_HEALTH, PICKUP_ONCE_TIMEOUT_SLOW, 0, 0, false, NULL) >= 0;
}

void RevealMapIcons()
{
    for (int i = 0; i < NUM_RADAR_TRACES; i++)
    {
        sRadarTrace &trace = CRadar::ms_RadarTrace[i];
        if (trace.BlipType != BLIPTYPE_UNUSED)
            trace.nBlipDisplayFlag = BLIPDISPLAY_BOTH;
    }
}

void FireExplosiveBullet(CPlayerPed *ped, CWeapon &weapon)
{
    CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(weapon.m_eWeaponType, WEAPONSKILL_STD);
    if (!info || info->GetWeaponFireType() != FIRETYPE_INSTANT_HIT)
        return;

    float range = info->GetWeaponRange();
    if (range < 1.0f)
        range = 100.0f;

    CVector muzzle = ped->GetPosition();
    muzzle.z += 0.6f;
    CVector source, target;
    TheCamera.Find3rdPersonCamTargetVector(range, muzzle, source, target);

    CColPoint colPoint;
    CEntity *hitEntity = NULL;
    if (CWorld::ProcessLineOfSight(source, target, colPoint, hitEntity, true, true, true, true, true, true, false,
                                   false))
        CExplosion::AddExplosion(NULL, ped, EXP_TYPE_TINY, colPoint.GetPosition(), 0, true, -1.0f, false);
}

void DiscardQueue()
{
    __atomic_store_n(&s_run->queueHead, __atomic_load_n(&s_run->queueTail, __ATOMIC_ACQUIRE), __ATOMIC_RELEASE);
}

void ResetAll()
{
    CPlayerPed *ped = FindPlayerPed();
    if (ped)
    {
        if (s_run->state.god)
            ped->SetPlayerCanBeDamaged(true);
        if (s_run->state.noFallDrown && s_run->state.savedDrowns)
            ped->m_nPedFlags.bDrownsInWater = true;
    }

    if (s_run->state.healthUp)
        SetHealthCap(false, ped);

    RestoreUnbreakable();
    RestoreLockedDoors();
    SetGameCheat(CCheat::SUPERPUNCH_CHEAT, false);
    SetGameCheat(CCheat::RIOT_CHEAT, false);
    SetGameCheat(CCheat::FLYINGCARS_CHEAT, false);

    s_run->state.god = false;
    s_run->state.neverWanted = false;
    s_run->state.infiniteSprint = false;
    s_run->state.infiniteAmmo = false;
    s_run->state.unbreakable = false;
    s_run->state.weatherMode = 0;
    s_run->state.wantedLock = false;
    s_run->state.wantedLevel = 0;
    s_run->state.healthUp = false;
    s_run->state.superPunch = false;
    s_run->state.noFallDrown = false;
    s_run->state.runSpeed = 0;
    s_run->state.freeze = false;
    s_run->state.freezeVehicle = NULL;
    s_run->state.freezeHasPos = false;
    s_run->state.flyCars = false;
    s_run->state.lockDoors = false;
    s_run->state.noReload = false;
    s_run->state.explosiveBullets = false;
    s_run->state.rapidFire = false;
    s_run->state.riot = false;
    s_run->state.pedDensity = 2;
    s_run->state.trafficDensity = 2;
    s_run->state.timeSpeed = 1;
    s_run->state.airHealth = 0.0f;
    s_run->state.lastWeapon = 0;
    s_run->state.lastClip = 0;
    s_run->state.result = CHEAT_RESULT_NONE;
    s_run->state.sentOnce = false;
    s_run->state.lastPacked = 0;
    s_run->state.lastPacked2 = 0;

    CPopulation::PedDensityMultiplier = 1.0f;
    CCarCtrl::CarDensityMultiplier = 1.0f;
    CTimer::SetTimeScale(1.0f);
    CWeather::ReleaseWeather();

    if (ped && ped->GetWantedLevel() > 0)
        ped->CheatWantedLevel(WANTED_CLEAN);
}

void HandleCommand(int command, int arg)
{
    CPlayerPed *ped = FindPlayerPed();
    CVehicle *vehicle = FindPlayerVehicle(0);

    if (!IsPlayingNow())
    {
        s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
        return;
    }

    switch (command)
    {
    case CHEAT_CMD_TOGGLE_GOD:
        s_run->state.god = !s_run->state.god;
        if (ped)
            ped->SetPlayerCanBeDamaged(s_run->state.god ? 0 : 1);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_NEVER_WANTED:
        s_run->state.neverWanted = !s_run->state.neverWanted;
        if (s_run->state.neverWanted)
        {
            s_run->state.wantedLock = false;
            if (ped && ped->GetWantedLevel() > 0)
                ped->CheatWantedLevel(WANTED_CLEAN);
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_SPRINT:
        s_run->state.infiniteSprint = !s_run->state.infiniteSprint;
        if (s_run->state.infiniteSprint && ped)
            ped->GetPlayerData()->m_fSprintEnergy = CStats::GetFatAndMuscleModifier(STAT_MODIFIER_SPRINT_ENERGY);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_MAX_HEALTH:
        if (ped)
        {
            CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
            ped->m_nHealth = (float)info.MaxHealth;
            ped->m_nArmour = (float)info.MaxArmour;
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_ADD_MONEY:
    {
        CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
        if (info.Score > PLAYER_MAX_SCORE - CHEAT_MONEY_ADD)
            info.Score = PLAYER_MAX_SCORE;
        else
            info.Score += CHEAT_MONEY_ADD;
        s_run->state.result = CHEAT_RESULT_OK;
        break;
    }

    case CHEAT_CMD_CLEAR_WANTED:
        if (ped)
            ped->CheatWantedLevel(WANTED_CLEAN);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_JETPACK:
        if (vehicle)
        {
            s_run->state.result = CHEAT_RESULT_LEAVE_VEHICLE;
            break;
        }
        if (ped && !ped->GetPedIntelligence()->GetTaskJetPack())
        {
            CTask *task = new CTaskSimpleJetPack(NULL, 10.0f, 0, NULL);
            CEventScriptCommand event(TASK_PRIORITY_PRIMARY, task, false);
            ped->GetPedIntelligence()->AddEvent(event, false);
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_INF_AMMO:
        s_run->state.infiniteAmmo = !s_run->state.infiniteAmmo;
        if (s_run->state.infiniteAmmo && ped)
            FillAmmo(ped);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_GIVE_WEAPON:
        if (!ContainsModel(s_giveWeapons, (int)(sizeof(s_giveWeapons) / sizeof(s_giveWeapons[0])), arg))
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        GiveCheatWeapon(ped, (eWeaponType)arg);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_GIVE_ALL_WEAPONS:
        CCheat::WeaponCheat1();
        CCheat::WeaponCheat2();
        CCheat::WeaponCheat3();
        GiveCheatWeapon(ped, WEAPONTYPE_MINIGUN);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SPAWN_VEHICLE:
        if (!ContainsModel(s_spawnModels, (int)(sizeof(s_spawnModels) / sizeof(s_spawnModels[0])), arg))
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_run->state.result = SpawnCheatVehicle(arg) ? CHEAT_RESULT_OK : CHEAT_RESULT_SPAWN_FAILED;
        break;

    case CHEAT_CMD_SET_VEHICLE_COLOR:
        if (!vehicle)
        {
            s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        SetVehicleColor(vehicle, arg);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_REPAIR_VEHICLE:
        if (!vehicle)
        {
            s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        vehicle->m_nHealth = VEHICLE_HEALTH_FULL;
        vehicle->Fix();
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_UNBREAKABLE:
        if (!vehicle)
        {
            s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        if (s_run->state.unbreakable)
        {
            s_run->state.unbreakable = false;
            RestoreUnbreakable();
        }
        else
        {
            s_run->state.unbreakable = true;
            ApplyUnbreakable(vehicle);
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_WEATHER:
        if (arg < 0 || arg > 7)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_run->state.weatherMode = arg;
        switch (arg)
        {
        case 1:
            CWeather::ForceWeatherNow(WEATHER_EXTRASUNNY_LA);
            break;
        case 2:
            CWeather::ForceWeatherNow(WEATHER_SUNNY_LA);
            break;
        case 3:
            CWeather::ForceWeatherNow(WEATHER_CLOUDY_LA);
            break;
        case 4:
            CWeather::ForceWeatherNow(WEATHER_RAINY_COUNTRYSIDE);
            break;
        case 5:
            CWeather::ForceWeatherNow(WEATHER_RAINY_COUNTRYSIDE);
            CWeather::Rain = 1.0f;
            CWeather::Wind = 1.0f;
            break;
        case 6:
            CWeather::ForceWeatherNow(WEATHER_FOGGY_SF);
            break;
        case 7:
            CWeather::ForceWeatherNow(WEATHER_SANDSTORM_DESERT);
            break;
        default:
            CWeather::ReleaseWeather();
            break;
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_HOUR:
        if (arg < 0 || arg > 23)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        // Day 0 leaves the game's day counter alone.
        CClock::SetGameClock((uint8)arg, 0, 0);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_RESET_ALL:
        ResetAll();
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_WANTED:
        if (arg < 0 || arg > 6)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        if (ped)
            ped->CheatWantedLevel(arg);
        s_run->state.wantedLevel = arg;
        s_run->state.neverWanted = false;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_WANTED_LOCK:
        s_run->state.wantedLock = !s_run->state.wantedLock;
        if (s_run->state.wantedLock)
        {
            s_run->state.neverWanted = false;
            if (ped)
                s_run->state.wantedLevel = ped->GetWantedLevel();
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_HEALTH_CAP:
        s_run->state.healthUp = !s_run->state.healthUp;
        SetHealthCap(s_run->state.healthUp, ped);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_SUPER_PUNCH:
        s_run->state.superPunch = !s_run->state.superPunch;
        SetGameCheat(CCheat::SUPERPUNCH_CHEAT, s_run->state.superPunch);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_NO_FALL_DROWN:
        s_run->state.noFallDrown = !s_run->state.noFallDrown;
        if (ped)
        {
            if (s_run->state.noFallDrown)
            {
                s_run->state.savedDrowns = ped->m_nPedFlags.bDrownsInWater != 0;
                ped->m_nPedFlags.bDrownsInWater = false;
            }
            else
            {
                ped->m_nPedFlags.bDrownsInWater = s_run->state.savedDrowns;
            }
        }
        s_run->state.airHealth = 0.0f;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_RUN_SPEED:
        if (arg < 0 || arg > 2)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_run->state.runSpeed = arg;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_FREEZE:
        s_run->state.freeze = !s_run->state.freeze;
        s_run->state.freezeHasPos = false;
        if (s_run->state.freeze)
        {
            if (vehicle)
            {
                s_run->state.freezeVehicle = vehicle;
                s_run->state.freezePos = vehicle->GetPosition();
            }
            else if (ped)
            {
                s_run->state.freezeVehicle = NULL;
                s_run->state.freezePos = ped->GetPosition();
            }
            else
            {
                s_run->state.freeze = false;
                break;
            }
            s_run->state.freezeHasPos = true;
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_FLIP_VEHICLE:
        if (!vehicle)
        {
            s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        FlipVehicle(vehicle);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SPEED_BOOST:
        if (!vehicle)
        {
            s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        BoostVehicle(vehicle);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_HYDRAULIC_JUMP:
        if (!vehicle)
        {
            s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        vehicle->m_vecMoveSpeed.z += 5.0f;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_FLY_CARS:
        s_run->state.flyCars = !s_run->state.flyCars;
        SetGameCheat(CCheat::FLYINGCARS_CHEAT, s_run->state.flyCars);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_LOCK_DOORS:
        if (s_run->state.lockDoors)
        {
            s_run->state.lockDoors = false;
            RestoreLockedDoors();
        }
        else
        {
            if (!vehicle)
            {
                s_run->state.result = CHEAT_RESULT_NO_VEHICLE;
                break;
            }
            s_run->state.lockDoors = true;
            ApplyLockedDoors(vehicle);
        }
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_DELETE_SPAWNED_VEHICLE:
    {
        CVehicle *spawned = s_run->state.spawnedVehicle;
        if (!spawned || !IsVehiclePointerValid(spawned))
        {
            s_run->state.spawnedVehicle = NULL;
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        if (spawned == vehicle)
        {
            s_run->state.result = CHEAT_RESULT_LEAVE_VEHICLE;
            break;
        }
        if (!spawned->CanBeDeleted())
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        DeleteSpawnedVehicle(vehicle);
        s_run->state.result = CHEAT_RESULT_OK;
        break;
    }

    case CHEAT_CMD_MAX_WEAPON_SKILL:
        CCheat::WeaponSkillsCheat();
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_NO_RELOAD:
        s_run->state.noReload = !s_run->state.noReload;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_EXPLOSIVE_BULLETS:
        s_run->state.explosiveBullets = !s_run->state.explosiveBullets;
        s_run->state.lastWeapon = 0;
        s_run->state.lastClip = 0;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_RAPID_FIRE:
        s_run->state.rapidFire = !s_run->state.rapidFire;
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_GIVE_STARTER_KIT:
        for (int i = 0; i < (int)(sizeof(s_starterKit) / sizeof(s_starterKit[0])); i++)
            GiveCheatWeapon(ped, (eWeaponType)s_starterKit[i]);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_GIVE_FULL_KIT:
        CCheat::WeaponCheat1();
        CCheat::WeaponCheat2();
        CCheat::WeaponCheat3();
        GiveCheatWeapon(ped, WEAPONTYPE_MINIGUN);
        if (ped)
            FillAmmo(ped);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_PED_DENSITY:
        if (arg < 0 || arg > 3)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_run->state.pedDensity = arg;
        CPopulation::PedDensityMultiplier = s_densityFactors[arg];
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_TRAFFIC_DENSITY:
        if (arg < 0 || arg > 3)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_run->state.trafficDensity = arg;
        CCarCtrl::CarDensityMultiplier = s_densityFactors[arg];
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_RIOT:
        s_run->state.riot = !s_run->state.riot;
        SetGameCheat(CCheat::RIOT_CHEAT, s_run->state.riot);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_CLEAR_TRAFFIC:
        ClearTraffic(vehicle);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_TIME_SPEED:
        if (arg < 0 || arg > 2)
        {
            s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_run->state.timeSpeed = arg;
        CTimer::SetTimeScale(s_timeScales[arg]);
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SHOW_ALL_MAP_ICONS:
        RevealMapIcons();
        s_run->state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SPAWN_HEALTH_PICKUP:
        s_run->state.result = SpawnHealthPickup(ped) ? CHEAT_RESULT_OK : CHEAT_RESULT_SPAWN_FAILED;
        break;

    default:
        s_run->state.result = CHEAT_RESULT_UNAVAILABLE;
        break;
    }
}

void DrainCommands()
{
    unsigned int head = __atomic_load_n(&s_run->queueHead, __ATOMIC_RELAXED);
    unsigned int tail = __atomic_load_n(&s_run->queueTail, __ATOMIC_ACQUIRE);
    while (head != tail)
    {
        CheatRequest &request = s_run->queue[head & CHEAT_QUEUE_MASK];
        head++;
        HandleCommand(request.command, request.arg);
    }
    __atomic_store_n(&s_run->queueHead, head, __ATOMIC_RELEASE);
}

void SendStateIfChanged(bool canOpen, bool inVehicle, int result)
{
    int hour = CClock::GetGameClockHours() & 0x1F;
    CPlayerPed *ped = FindPlayerPed();
    CVehicle *vehicle = FindPlayerVehicle(0);

    int wanted = s_run->state.wantedLock ? s_run->state.wantedLevel : (ped ? ped->GetWantedLevel() : 0);
    if (wanted < 0)
        wanted = 0;
    if (wanted > 6)
        wanted = 6;

    int vehicleHealth = 0;
    if (vehicle)
    {
        float percent = vehicle->m_nHealth * 0.1f;
        if (percent < 0.0f)
            percent = 0.0f;
        if (percent > 100.0f)
            percent = 100.0f;
        vehicleHealth = (int)percent;
    }

    bool hasSpawned = s_run->state.spawnedVehicle && IsVehiclePointerValid(s_run->state.spawnedVehicle);

    int packed = 0;
    if (canOpen)
        packed |= 1;
    if (inVehicle)
        packed |= 2;
    if (s_run->state.god)
        packed |= 4;
    if (s_run->state.neverWanted)
        packed |= 8;
    if (s_run->state.infiniteSprint)
        packed |= 16;
    if (s_run->state.infiniteAmmo)
        packed |= 32;
    if (s_run->state.unbreakable)
        packed |= 64;
    if (s_run->state.wantedLock)
        packed |= 128;
    packed |= (result & 0xF) << 8;
    packed |= (s_run->state.weatherMode & 0x1F) << 12;
    packed |= hour << 17;
    packed |= (wanted & 7) << 22;
    packed |= (s_run->state.runSpeed & 3) << 25;
    if (s_run->state.freeze)
        packed |= (int)(1u << 27);
    if (s_run->state.superPunch)
        packed |= (int)(1u << 28);
    if (s_run->state.noFallDrown)
        packed |= (int)(1u << 29);
    if (s_run->state.noReload)
        packed |= (int)(1u << 30);
    if (s_run->state.explosiveBullets)
        packed |= (int)(1u << 31);

    int packed2 = 0;
    if (s_run->state.rapidFire)
        packed2 |= 1;
    if (s_run->state.flyCars)
        packed2 |= 2;
    if (s_run->state.lockDoors)
        packed2 |= 4;
    if (s_run->state.riot)
        packed2 |= 8;
    packed2 |= (s_run->state.pedDensity & 3) << 5;
    packed2 |= (s_run->state.trafficDensity & 3) << 7;
    packed2 |= (s_run->state.timeSpeed & 3) << 9;
    if (s_run->state.healthUp)
        packed2 |= 1 << 11;
    packed2 |= (vehicleHealth & 0x7F) << 12;
    if (hasSpawned)
        packed2 |= 1 << 19;

    bool first = !s_run->state.sentOnce;
    if (first || packed != s_run->state.lastPacked)
    {
        s_run->state.lastPacked = packed;
        SendState(packed);
    }
    if (first || packed2 != s_run->state.lastPacked2)
    {
        s_run->state.lastPacked2 = packed2;
        SendState2(packed2);
    }
    s_run->state.sentOnce = true;
}

} // namespace

// osw_linux.cpp's gtasa_main creates the run at entry and frees it on every
// return path. The UI thread only reaches the run through PortCheatCommand,
// which holds s_runMutex.
extern "C" void PortCheatRunBegin(void)
{
    CheatRun *run = new CheatRun;
    pthread_mutex_lock(&s_runMutex);
    s_run = run;
    pthread_mutex_unlock(&s_runMutex);
}

extern "C" void PortCheatRunEnd(void)
{
    pthread_mutex_lock(&s_runMutex);
    CheatRun *run = s_run;
    s_run = NULL;
    pthread_mutex_unlock(&s_runMutex);
    delete run;
}

// osw_linux.cpp calls this on the game thread just before the game shuts down
// for a load or a new game.
extern "C" void PortCheatResetForRestart(void)
{
    if (!s_run)
        return;
    ResetAll();
    s_run->state.spawnedVehicle = NULL;
    DiscardQueue();
}

// osw_linux.cpp calls this on the game thread after a save load. Removes the
// cheat changes that the save file stored, but keeps the saved health and
// armour. The cheat's 200 cap is not saved state: max health comes from the
// saved MAX_HEALTH stat, and max armour goes back to the game's 100.
extern "C" void PortCheatAfterLoad(void)
{
    if (!s_run || !__atomic_load_n(&s_enabled, __ATOMIC_ACQUIRE))
        return;

    CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
    CPlayerPed *ped = FindPlayerPed();

    CTimer::SetTimeScale(1.0f);
    CWeather::ReleaseWeather();

    // CPlayerInfo::Process gives the player this maximum health each frame,
    // from the saved MAX_HEALTH stat (100 to 176). Use the same value here so
    // the saved health is kept against the max the game will use.
    float maxHealth = CStats::GetFatAndMuscleModifier(STAT_MODIFIER_MAX_HEALTH);
    info.MaxHealth = (UInt8)maxHealth;
    if (info.MaxArmour > CHEAT_NORMAL_HEALTH)
        info.MaxArmour = CHEAT_NORMAL_HEALTH;
    if (ped)
    {
        ped->m_nMaxHealth = maxHealth;
        if (ped->m_nHealth > (float)info.MaxHealth)
            ped->m_nHealth = (float)info.MaxHealth;
        if (ped->m_nArmour > (float)info.MaxArmour)
            ped->m_nArmour = (float)info.MaxArmour;
    }
}

// GameActivity sets this from the launcher's Cheat menu switch.
extern "C" void PortCheatSetEnabled(int enabled)
{
    __atomic_store_n(&s_enabled, enabled ? 1 : 0, __ATOMIC_RELEASE);
}

// GameActivity's overlay posts one command per tap.
extern "C" void PortCheatCommand(int command, int arg)
{
    if (!__atomic_load_n(&s_enabled, __ATOMIC_ACQUIRE))
        return;

    pthread_mutex_lock(&s_runMutex);
    CheatRun *run = s_run;
    if (run)
    {
        unsigned int tail = __atomic_load_n(&run->queueTail, __ATOMIC_RELAXED);
        unsigned int head = __atomic_load_n(&run->queueHead, __ATOMIC_ACQUIRE);
        if (tail - head < CHEAT_QUEUE_SIZE)
        {
            run->queue[tail & CHEAT_QUEUE_MASK].command = command;
            run->queue[tail & CHEAT_QUEUE_MASK].arg = arg;
            __atomic_store_n(&run->queueTail, tail + 1, __ATOMIC_RELEASE);
        }
    }
    pthread_mutex_unlock(&s_runMutex);
}

// Called once a frame by osw_linux.cpp's MessageLoop, before the game's own
// state machine runs. The menu never pauses the game.
extern "C" void PortCheatTick(void)
{
    if (!__atomic_load_n(&s_enabled, __ATOMIC_ACQUIRE))
    {
        if (s_run && s_run->wasEnabled)
        {
            ResetAll();
            DiscardQueue();
            s_run->wasEnabled = false;
        }
        return;
    }
    if (!s_run)
        return;
    s_run->wasEnabled = true;

    // Drain first so a result set by this frame's command is in the state below.
    DrainCommands();
    int result = s_run->state.result;
    s_run->state.result = CHEAT_RESULT_NONE;

    CPlayerPed *ped = FindPlayerPed();
    CVehicle *vehicle = FindPlayerVehicle(0);
    bool playing = IsPlayingNow();
    bool menuOpen = FrontEndMenuManager.m_field5c != 0;
    bool cutscene = CCutsceneMgr::IsCutsceneRunning() != 0;

    if (s_run->state.unbreakable)
    {
        if (!playing || menuOpen || cutscene || !vehicle)
        {
            s_run->state.unbreakable = false;
            RestoreUnbreakable();
        }
        else
        {
            ApplyUnbreakable(vehicle);
        }
    }

    if (s_run->state.lockDoors)
    {
        if (!playing || menuOpen || cutscene || !vehicle)
        {
            s_run->state.lockDoors = false;
            RestoreLockedDoors();
        }
        else
        {
            ApplyLockedDoors(vehicle);
        }
    }

    if (s_run->state.healthUp)
        KeepHealthCap();

    if (playing)
    {
        SetGameCheat(CCheat::SUPERPUNCH_CHEAT, s_run->state.superPunch);
        SetGameCheat(CCheat::RIOT_CHEAT, s_run->state.riot);
        SetGameCheat(CCheat::FLYINGCARS_CHEAT, s_run->state.flyCars);
        CPopulation::PedDensityMultiplier = s_densityFactors[s_run->state.pedDensity];
        CCarCtrl::CarDensityMultiplier = s_densityFactors[s_run->state.trafficDensity];
        if (s_run->state.timeSpeed != 1)
            CTimer::SetTimeScale(s_timeScales[s_run->state.timeSpeed]);
    }

    if (ped && playing)
    {
        if (s_run->state.god)
            ped->SetPlayerCanBeDamaged(false);

        if (s_run->state.neverWanted && ped->GetWantedLevel() > 0)
            ped->CheatWantedLevel(WANTED_CLEAN);

        if (s_run->state.wantedLock && ped->GetWantedLevel() != s_run->state.wantedLevel)
            ped->CheatWantedLevel(s_run->state.wantedLevel);

        if (s_run->state.infiniteSprint)
            ped->GetPlayerData()->m_fSprintEnergy = CStats::GetFatAndMuscleModifier(STAT_MODIFIER_SPRINT_ENERGY);

        if (s_run->state.infiniteAmmo)
            FillAmmo(ped);

        if (s_run->state.noFallDrown)
        {
            ped->m_nPedFlags.bDrownsInWater = false;
            if (!vehicle)
            {
                if (!ped->GetIsStanding())
                {
                    s_run->state.airHealth = ped->m_nHealth;
                }
                else
                {
                    if (s_run->state.airHealth > 0.0f && ped->m_nHealth > 0.0f && ped->m_nHealth < s_run->state.airHealth)
                        ped->m_nHealth = s_run->state.airHealth;
                    s_run->state.airHealth = 0.0f;
                }
            }
            else
            {
                s_run->state.airHealth = 0.0f;
            }
        }

        CWeapon &weapon = *ped->GetWeapon();
        if (s_run->state.noReload && weapon.m_eState == WEAPONSTATE_RELOADING &&
            weapon.m_eWeaponType < WEAPONTYPE_LAST_WEAPONTYPE && weapon.m_nAmmoTotal > 0)
        {
            CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(weapon.m_eWeaponType, ped->GetWeaponSkill(weapon.m_eWeaponType));
            if (info)
            {
                int clip = info->GetWeaponAmmo();
                if (clip > 0)
                {
                    weapon.m_nAmmoInClip = clip;
                    if (weapon.m_nAmmoTotal < clip)
                        weapon.m_nAmmoTotal = clip;
                    weapon.m_eState = WEAPONSTATE_READY;
                    weapon.m_nTimer = 0;
                }
            }
        }

        if (s_run->state.rapidFire && weapon.m_eWeaponType < WEAPONTYPE_LAST_WEAPONTYPE && weapon.m_nTimer > 0)
        {
            CWeaponInfo *info = CWeaponInfo::GetWeaponInfo(weapon.m_eWeaponType, ped->GetWeaponSkill(weapon.m_eWeaponType));
            if (info && info->GetWeaponFiringRate() > 0)
            {
                uint32 limit = CTimer::GetTimeInMilliseconds() + (uint32)(info->GetWeaponFiringRate() / 4);
                if (weapon.m_nTimer > limit)
                    weapon.m_nTimer = limit;
            }
        }

        if (s_run->state.explosiveBullets && weapon.m_eWeaponType == s_run->state.lastWeapon &&
            weapon.m_nAmmoInClip < s_run->state.lastClip && s_run->state.lastClip - weapon.m_nAmmoInClip <= 5)
            FireExplosiveBullet(ped, weapon);
        s_run->state.lastWeapon = weapon.m_eWeaponType;
        s_run->state.lastClip = weapon.m_nAmmoInClip;
    }
    else if (s_run->state.god && ped && menuOpen)
    {
        // keep the flag while the game's own menu is open; it is not saved
        ped->SetPlayerCanBeDamaged(false);
    }

    SendStateIfChanged(playing, vehicle != NULL, result);
}

// Called once a frame after the game update. It only moves the player for
// the run speed boost and holds the frozen position.
extern "C" void PortCheatLateTick(void)
{
    if (!__atomic_load_n(&s_enabled, __ATOMIC_ACQUIRE))
        return;
    if (!s_run)
        return;
    if (s_run->state.runSpeed == 0 && !s_run->state.freeze)
        return;

    CPlayerPed *ped = FindPlayerPed();
    CVehicle *vehicle = FindPlayerVehicle(0);
    if (!ped || !IsPlayingNow())
        return;

    if (!vehicle && s_run->state.runSpeed > 0 && s_run->state.runSpeed < 3 && ped->GetIsStanding())
    {
        float mult = s_runMultipliers[s_run->state.runSpeed];
        if (mult > 1.0f)
        {
            float extra = (mult - 1.0f) * CTimer::GetTimeStep();
            float dx = ped->m_vecCurrentVelocity.x * extra;
            float dy = ped->m_vecCurrentVelocity.y * extra;
            if (dx * dx + dy * dy > 0.000001f)
            {
                CVector position = ped->GetPosition();
                position.x += dx;
                position.y += dy;
                ped->SetPosition(position);
            }
        }
    }

    if (s_run->state.freeze)
    {
        CPhysical *target = vehicle ? (CPhysical *)vehicle : (CPhysical *)ped;
        bool changed = !s_run->state.freezeHasPos;
        if (vehicle)
        {
            if (s_run->state.freezeVehicle != vehicle)
                changed = true;
            if (changed)
            {
                s_run->state.freezeVehicle = vehicle;
                s_run->state.freezePos = vehicle->GetPosition();
                s_run->state.freezeHasPos = true;
            }
        }
        else
        {
            if (s_run->state.freezeVehicle != NULL)
                changed = true;
            if (changed)
            {
                s_run->state.freezeVehicle = NULL;
                s_run->state.freezePos = ped->GetPosition();
                s_run->state.freezeHasPos = true;
            }
        }
        target->SetPosition(s_run->state.freezePos);
        target->SetMoveSpeed(0.0f, 0.0f, 0.0f);
    }
}
