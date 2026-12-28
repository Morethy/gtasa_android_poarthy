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
#include "Control/script.h"
#include "Control/gamelogic.h"
#include "Control/cheat.h"
#include "ModelInfo/ModelInfo.h"
#include "ModelInfo/VehicleModelInfo.h"
#include "Renderer/Streaming.h"
#include "Renderer/weather.h"
#include "Peds/Ped.h"
#include "Peds/PlayerPed.h"
#include "Peds/PedIntelligence.h"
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
#include "Event/Events.h"
#include "Task/TaskJumpFall.h"
#include "Task/TaskTypes.h"
#include "FrontEnd/Frontend.h"
#include "Animation/CutsceneMgr.h"
#include "Core/ModelIds.h"
#include "Core/Physical.h"
#include "win/GameState.h"

#include <math.h>

#if defined(__ANDROID__)
#include <SDL_system.h>
#endif

// osw_linux.cpp's main-loop state (win/GameState.h's values).
extern uint32 gGameState;

// SDLActivity's COMMAND_USER is 0x8000; the pad uses +1 and the mission
// dialog +2, so the cheat state uses +3.
#define PORT_MESSAGE_CHEAT_STATE 0x8003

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
    CHEAT_CMD_SET_HOUR = 16
};

// Results packed into bits 8..11 of the state message.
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

namespace
{
struct CheatRequest
{
    int command;
    int arg;
};

CheatRequest s_queue[CHEAT_QUEUE_SIZE];
volatile unsigned int s_queueHead;  // game thread reads here
volatile unsigned int s_queueTail;  // UI thread writes here

// Set by GameActivity (launcher switch), read by the game thread.
volatile int s_enabled;
bool s_wasEnabled;

// Written by the game thread, read by the UI thread only through the state message.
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

    int lastPacked;
    bool sentOnce;

    CheatState()
        : god(false), neverWanted(false), infiniteSprint(false), infiniteAmmo(false), unbreakable(false), weatherMode(0),
          result(CHEAT_RESULT_NONE), unbreakableVehicle(NULL), savedCanBeDamaged(true), savedIgnoresExplosions(false),
          savedTyresDontBurst(false), savedPetrolTankWeak(true), lastPacked(0), sentOnce(false)
    {
    }
};

CheatState s_state;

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

void RestoreUnbreakable()
{
    CVehicle *vehicle = s_state.unbreakableVehicle;
    s_state.unbreakableVehicle = NULL;
    if (!vehicle || !IsVehiclePointerValid(vehicle))
        return;

    vehicle->SetCanBeDamaged(s_state.savedCanBeDamaged);
    vehicle->SetIgnoresExplosions(s_state.savedIgnoresExplosions);
    vehicle->m_nVehicleFlags.bTyresDontBurst = s_state.savedTyresDontBurst;
    vehicle->m_nVehicleFlags.bPetrolTankIsWeakPoint = s_state.savedPetrolTankWeak;
}

void ApplyUnbreakable(CVehicle *vehicle)
{
    if (!vehicle || vehicle == s_state.unbreakableVehicle)
        return;

    RestoreUnbreakable();
    s_state.unbreakableVehicle = vehicle;
    s_state.savedCanBeDamaged = vehicle->m_nVehicleFlags.bCanBeDamaged != 0;
    s_state.savedIgnoresExplosions = vehicle->GetIgnoresExplosions();
    s_state.savedTyresDontBurst = vehicle->m_nVehicleFlags.bTyresDontBurst != 0;
    s_state.savedPetrolTankWeak = vehicle->m_nVehicleFlags.bPetrolTankIsWeakPoint != 0;

    vehicle->SetCanBeDamaged(false);
    vehicle->SetIgnoresExplosions(true);
    vehicle->m_nVehicleFlags.bTyresDontBurst = true;
    vehicle->m_nVehicleFlags.bPetrolTankIsWeakPoint = false;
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

void ResetAll()
{
    CPlayerPed *ped = FindPlayerPed();
    if (ped && s_state.god)
        ped->SetPlayerCanBeDamaged(true);

    RestoreUnbreakable();
    s_state.god = false;
    s_state.neverWanted = false;
    s_state.infiniteSprint = false;
    s_state.infiniteAmmo = false;
    s_state.unbreakable = false;
    s_state.weatherMode = 0;
    s_state.result = CHEAT_RESULT_NONE;
    s_state.sentOnce = false;
    s_state.lastPacked = 0;

    CWeather::ReleaseWeather();

    __atomic_store_n(&s_queueHead, __atomic_load_n(&s_queueTail, __ATOMIC_ACQUIRE), __ATOMIC_RELEASE);
}

void HandleCommand(int command, int arg)
{
    CPlayerPed *ped = FindPlayerPed();
    CVehicle *vehicle = FindPlayerVehicle(0);

    if (!IsPlayingNow())
    {
        s_state.result = CHEAT_RESULT_UNAVAILABLE;
        return;
    }

    switch (command)
    {
    case CHEAT_CMD_TOGGLE_GOD:
        s_state.god = !s_state.god;
        if (ped)
            ped->SetPlayerCanBeDamaged(s_state.god ? 0 : 1);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_NEVER_WANTED:
        s_state.neverWanted = !s_state.neverWanted;
        if (s_state.neverWanted && ped && ped->GetWantedLevel() > 0)
            ped->CheatWantedLevel(WANTED_CLEAN);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_SPRINT:
        s_state.infiniteSprint = !s_state.infiniteSprint;
        if (s_state.infiniteSprint && ped)
            ped->GetPlayerData()->m_fSprintEnergy = CStats::GetFatAndMuscleModifier(STAT_MODIFIER_SPRINT_ENERGY);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_MAX_HEALTH:
        if (ped)
        {
            CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
            ped->m_nHealth = (float)info.MaxHealth;
            ped->m_nArmour = (float)info.MaxArmour;
        }
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_ADD_MONEY:
    {
        CPlayerInfo &info = CWorld::Players[CWorld::PlayerInFocus];
        if (info.Score > PLAYER_MAX_SCORE - CHEAT_MONEY_ADD)
            info.Score = PLAYER_MAX_SCORE;
        else
            info.Score += CHEAT_MONEY_ADD;
        s_state.result = CHEAT_RESULT_OK;
        break;
    }

    case CHEAT_CMD_CLEAR_WANTED:
        if (ped)
            ped->CheatWantedLevel(WANTED_CLEAN);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_JETPACK:
        if (vehicle)
        {
            s_state.result = CHEAT_RESULT_LEAVE_VEHICLE;
            break;
        }
        if (ped && !ped->GetPedIntelligence()->GetTaskJetPack())
        {
            CTask *task = new CTaskSimpleJetPack(NULL, 10.0f, 0, NULL);
            CEventScriptCommand event(TASK_PRIORITY_PRIMARY, task, false);
            ped->GetPedIntelligence()->AddEvent(event, false);
        }
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_INF_AMMO:
        s_state.infiniteAmmo = !s_state.infiniteAmmo;
        if (s_state.infiniteAmmo && ped)
            FillAmmo(ped);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_GIVE_WEAPON:
        if (!ContainsModel(s_giveWeapons, (int)(sizeof(s_giveWeapons) / sizeof(s_giveWeapons[0])), arg))
        {
            s_state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        GiveCheatWeapon(ped, (eWeaponType)arg);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_GIVE_ALL_WEAPONS:
        CCheat::WeaponCheat1();
        CCheat::WeaponCheat2();
        CCheat::WeaponCheat3();
        GiveCheatWeapon(ped, WEAPONTYPE_MINIGUN);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SPAWN_VEHICLE:
        if (!ContainsModel(s_spawnModels, (int)(sizeof(s_spawnModels) / sizeof(s_spawnModels[0])), arg))
        {
            s_state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_state.result = SpawnCheatVehicle(arg) ? CHEAT_RESULT_OK : CHEAT_RESULT_SPAWN_FAILED;
        break;

    case CHEAT_CMD_SET_VEHICLE_COLOR:
        if (!vehicle)
        {
            s_state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        SetVehicleColor(vehicle, arg);
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_REPAIR_VEHICLE:
        if (!vehicle)
        {
            s_state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        vehicle->m_nHealth = VEHICLE_HEALTH_FULL;
        vehicle->Fix();
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_TOGGLE_UNBREAKABLE:
        if (!vehicle)
        {
            s_state.result = CHEAT_RESULT_NO_VEHICLE;
            break;
        }
        if (s_state.unbreakable)
        {
            s_state.unbreakable = false;
            RestoreUnbreakable();
        }
        else
        {
            s_state.unbreakable = true;
            ApplyUnbreakable(vehicle);
        }
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_WEATHER:
        if (arg < 0 || arg > 7)
        {
            s_state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        s_state.weatherMode = arg;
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
        s_state.result = CHEAT_RESULT_OK;
        break;

    case CHEAT_CMD_SET_HOUR:
        if (arg < 0 || arg > 23)
        {
            s_state.result = CHEAT_RESULT_UNAVAILABLE;
            break;
        }
        // Day 0 leaves the game's day counter alone.
        CClock::SetGameClock((uint8)arg, 0, 0);
        s_state.result = CHEAT_RESULT_OK;
        break;

    default:
        s_state.result = CHEAT_RESULT_UNAVAILABLE;
        break;
    }
}

void DrainCommands()
{
    unsigned int head = __atomic_load_n(&s_queueHead, __ATOMIC_RELAXED);
    unsigned int tail = __atomic_load_n(&s_queueTail, __ATOMIC_ACQUIRE);
    while (head != tail)
    {
        CheatRequest &request = s_queue[head & CHEAT_QUEUE_MASK];
        head++;
        HandleCommand(request.command, request.arg);
    }
    __atomic_store_n(&s_queueHead, head, __ATOMIC_RELEASE);
}

void SendStateIfChanged(bool canOpen, bool inVehicle, int result)
{
    int hour = CClock::GetGameClockHours() & 0x1F;
    int packed = 0;
    if (canOpen)
        packed |= 1;
    if (inVehicle)
        packed |= 2;
    if (s_state.god)
        packed |= 4;
    if (s_state.neverWanted)
        packed |= 8;
    if (s_state.infiniteSprint)
        packed |= 16;
    if (s_state.infiniteAmmo)
        packed |= 32;
    if (s_state.unbreakable)
        packed |= 64;
    packed |= (result & 0xF) << 8;
    packed |= (s_state.weatherMode & 0x1F) << 12;
    packed |= hour << 17;

    if (s_state.sentOnce && packed == s_state.lastPacked)
        return;

    s_state.sentOnce = true;
    s_state.lastPacked = packed;
    SendState(packed);
}

} // namespace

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

    unsigned int tail = __atomic_load_n(&s_queueTail, __ATOMIC_RELAXED);
    unsigned int head = __atomic_load_n(&s_queueHead, __ATOMIC_ACQUIRE);
    if (tail - head >= CHEAT_QUEUE_SIZE)
        return;

    s_queue[tail & CHEAT_QUEUE_MASK].command = command;
    s_queue[tail & CHEAT_QUEUE_MASK].arg = arg;
    __atomic_store_n(&s_queueTail, tail + 1, __ATOMIC_RELEASE);
}

// Called once a frame by osw_linux.cpp's MessageLoop, before the game's own
// state machine runs. The menu never pauses the game.
extern "C" void PortCheatTick(void)
{
    if (!__atomic_load_n(&s_enabled, __ATOMIC_ACQUIRE))
    {
        if (s_wasEnabled)
        {
            ResetAll();
            s_wasEnabled = false;
        }
        return;
    }
    s_wasEnabled = true;

    // Drain first so a result set by this frame's command is in the state below.
    DrainCommands();
    int result = s_state.result;
    s_state.result = CHEAT_RESULT_NONE;

    CPlayerPed *ped = FindPlayerPed();
    CVehicle *vehicle = FindPlayerVehicle(0);
    bool playing = IsPlayingNow();
    bool menuOpen = FrontEndMenuManager.m_field5c != 0;
    bool cutscene = CCutsceneMgr::IsCutsceneRunning() != 0;

    if (s_state.unbreakable)
    {
        if (!playing || menuOpen || cutscene || !vehicle)
        {
            s_state.unbreakable = false;
            RestoreUnbreakable();
        }
        else
        {
            ApplyUnbreakable(vehicle);
        }
    }

    if (ped && playing)
    {
        if (s_state.god)
            ped->SetPlayerCanBeDamaged(false);

        if (s_state.neverWanted && ped->GetWantedLevel() > 0)
            ped->CheatWantedLevel(WANTED_CLEAN);

        if (s_state.infiniteSprint)
            ped->GetPlayerData()->m_fSprintEnergy = CStats::GetFatAndMuscleModifier(STAT_MODIFIER_SPRINT_ENERGY);

        if (s_state.infiniteAmmo)
            FillAmmo(ped);
    }
    else if (s_state.god && ped && menuOpen)
    {
        // keep the flag while the game's own menu is open; it is not saved
        ped->SetPlayerCanBeDamaged(false);
    }

    SendStateIfChanged(playing, vehicle != NULL, result);
}
