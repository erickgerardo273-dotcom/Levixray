// Vigia - panel de jugadores y coordenadas para moderar tu propio server.
// Autor: erickzgcs. Minecraft Bedrock Android 1.26.71 (arm64), LeviLauncher.
//
// Límite importante: es un mod de cliente. Solo conoce las coordenadas de los jugadores que el
// server le manda (los cercanos, en tu dimensión). De los demás muestra el nombre y, si ya los
// viste, su última posición.
//
// Offsets, firmas y el enganche de PlayerListPacket tomados de BedrockTools (MIT License,
// Copyright (c) 2026 RadiantByte). Ver LICENSE-BedrockTools.

#include <android/log.h>
#include <pl/Input.hpp>
#include <pl/Mod.hpp>
#include <pl/ModMenu.hpp>
#include <pl/memory/Hook.hpp>
#include <pl/memory/Signature.hpp>

#include <algorithm>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <map>
#include <mutex>
#include <string>
#include <vector>

#include "signatures.hpp"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "Vigia", __VA_ARGS__)

extern "C" void vigiaPlayerListHook();

namespace {

using namespace pl::modmenu;
using Clock = std::chrono::steady_clock;

constexpr const char* kLibrary = "libminecraftpe.so";
constexpr const char* kModuleId = "vigia.panel";
constexpr const char* kButtonId = "vigia.boton";

// Offsets de 1.26.71
constexpr std::size_t kActorLevel = 0x1F0;
constexpr std::size_t kActorStateVector = 0x230;
constexpr std::size_t kPlayerName = 0xB40;
constexpr std::size_t kEntriesBegin = 0x30;
constexpr std::size_t kEntriesEnd = 0x38;
constexpr std::size_t kEntrySize = 0xB8;
constexpr std::size_t kEntryUuid = 0x08;
constexpr std::size_t kEntryName = 0x20;
constexpr std::size_t kEntryVariant = 0xB0;

struct Vec3 { float x, y, z; };
struct Uuid { uint8_t b[16]; };

struct Info {
    Uuid uuid{};
    bool hasUuid = false;
    bool online = true;
    bool near = false;      // el server lo está mandando ahora mismo
    bool hasPos = false;
    Vec3 pos{};
    Clock::time_point seen{};
};

std::mutex gMutex;  // protege todo lo de abajo
std::map<std::string, Info> gPlayers;
std::string gSelf;
Vec3 gSelfPos{};
void* gLevel = nullptr;
bool gVisible = false;
float gX = 60.f, gY = 120.f;
int gTextSize = 28;
int gMaxRows = 8;
int gScroll = 0;

// estado del dedo
int gPointer = -1;
bool gDragTitle = false;
float gLastX = 0, gLastY = 0, gAccum = 0;

using TickFn = void (*)(void*);
using ActorListFn = std::vector<void*> (*)(const void*);
using IsPlayerFn = bool (*)(void*);

TickFn gTickOrig = nullptr;
ActorListFn gActorList = nullptr;
IsPlayerFn gIsPlayer = nullptr;
void* gPacketOrig = nullptr;
void* gTickTarget = nullptr;
void* gPacketTarget = nullptr;
int gTicks = 0;
std::string gStatus = "Iniciando";

float rowHeight() { return gTextSize * 1.5f; }
float panelWidth() { return gTextSize * 24.f; }

std::string readName(const void* address) {
    const auto& s = *reinterpret_cast<const std::string*>(address);
    if (s.empty() || s.size() > 64) return {};
    return s;
}

bool readPos(void* actor, Vec3& out) {
    const auto svc = *reinterpret_cast<uintptr_t*>(reinterpret_cast<uintptr_t>(actor) + kActorStateVector);
    if (svc < 0x1000) return false;
    out = *reinterpret_cast<const Vec3*>(svc);
    return std::isfinite(out.x) && std::isfinite(out.y) && std::isfinite(out.z);
}

void add(std::vector<DrawCommand>& cmds, DrawCommandType type, float x, float y, float w, float h, uint32_t color,
         const std::string& text = {}) {
    DrawCommand c;
    c.type = type;
    c.x = x;
    c.y = y;
    c.w = w;
    c.h = h;
    c.color = color;
    c.size = type == DrawCommandType::Text ? static_cast<float>(gTextSize) : 0.f;
    c.text = text;
    cmds.push_back(std::move(c));
}

// Llamar con gMutex tomado.
void draw() {
    std::vector<DrawCommand> cmds;
    if (!gVisible) {
        submitDrawCommands(kModuleId, cmds);
        return;
    }

    std::vector<std::pair<std::string, const Info*>> list;
    for (const auto& [name, info] : gPlayers)
        if (info.online && name != gSelf) list.emplace_back(name, &info);
    std::stable_sort(list.begin(), list.end(),
                     [](const auto& a, const auto& b) { return a.second->near > b.second->near; });

    const int total = static_cast<int>(list.size());
    const int rows = std::min(total, gMaxRows);
    gScroll = std::clamp(gScroll, 0, std::max(0, total - gMaxRows));

    const float rh = rowHeight(), w = panelWidth();
    const float h = rh * (std::max(rows, 1) + 2);
    const float base = gTextSize * 1.1f;  // línea base del texto dentro de la fila

    add(cmds, DrawCommandType::RectFilled, gX, gY, w, h, 0xD0101418);
    add(cmds, DrawCommandType::RectFilled, gX, gY, w, rh, 0xFF1F6F4A);
    add(cmds, DrawCommandType::Text, gX + 10, gY + base, 0, gTextSize, 0xFFFFFFFF,
        "Jugadores: " + std::to_string(total) + "   (arrastra aquí)");
    add(cmds, DrawCommandType::Text, gX + 10, gY + rh + base, 0, gTextSize, 0xFF9AA5B1, "Nombre");
    add(cmds, DrawCommandType::Text, gX + w * 0.42f, gY + rh + base, 0, gTextSize, 0xFF9AA5B1, "X  Y  Z");

    if (total == 0)
        add(cmds, DrawCommandType::Text, gX + 10, gY + rh * 2 + base, 0, gTextSize, 0xFFB5B9C2,
            gStatus.empty() ? "No hay otros jugadores" : gStatus);

    const auto now = Clock::now();
    for (int i = 0; i < rows; ++i) {
        const auto& [name, info] = list[gScroll + i];
        const float y = gY + rh * (i + 2) + base;
        const uint32_t color = info->near ? 0xFF7CFFA0 : (info->hasPos ? 0xFFFFD34F : 0xFF8A929C);

        char coords[96];
        if (!info->hasPos) {
            std::snprintf(coords, sizeof(coords), "fuera de alcance");
        } else {
            // La posición que da el juego es la de los ojos; los pies están 1.62 más abajo.
            const int x = static_cast<int>(std::floor(info->pos.x));
            const int py = static_cast<int>(std::floor(info->pos.y - 1.62f));
            const int z = static_cast<int>(std::floor(info->pos.z));
            if (info->near) {
                const float dx = info->pos.x - gSelfPos.x, dz = info->pos.z - gSelfPos.z;
                std::snprintf(coords, sizeof(coords), "%d %d %d  (%dm)", x, py, z,
                              static_cast<int>(std::sqrt(dx * dx + dz * dz)));
            } else {
                const long secs = std::chrono::duration_cast<std::chrono::seconds>(now - info->seen).count();
                std::snprintf(coords, sizeof(coords), "%d %d %d  hace %ld%s", x, py, z,
                              secs < 60 ? secs : secs / 60, secs < 60 ? "s" : "min");
            }
        }
        add(cmds, DrawCommandType::Text, gX + 10, y, 0, gTextSize, color, name.substr(0, 16));
        add(cmds, DrawCommandType::Text, gX + w * 0.42f, y, 0, gTextSize, color, coords);
    }

    if (total > rows) {
        const float track = rh * rows;
        const float thumb = track * rows / total;
        add(cmds, DrawCommandType::RectFilled, gX + w - 8, gY + rh * 2 + track * gScroll / total, 6, thumb,
            0xFFB5B9C2);
    }
    submitDrawCommands(kModuleId, cmds);
}

void scan(void* self) {
    const auto base = reinterpret_cast<uintptr_t>(self);
    void* level = *reinterpret_cast<void**>(base + kActorLevel);
    if (!level || !gActorList || !gIsPlayer) return;

    const std::string selfName = readName(reinterpret_cast<void*>(base + kPlayerName));
    const auto actors = gActorList(level);

    std::lock_guard<std::mutex> lock(gMutex);
    if (level != gLevel) {  // otro mundo: las posiciones viejas ya no valen
        gLevel = level;
        for (auto& [name, info] : gPlayers) info.hasPos = false;
    }
    gSelf = selfName;
    readPos(self, gSelfPos);
    for (auto& [name, info] : gPlayers) info.near = false;

    const auto now = Clock::now();
    for (void* actor : actors) {
        if (!actor || actor == self || !gIsPlayer(actor)) continue;
        const std::string name = readName(reinterpret_cast<void*>(reinterpret_cast<uintptr_t>(actor) + kPlayerName));
        Vec3 pos{};
        if (name.empty() || !readPos(actor, pos)) continue;
        Info& info = gPlayers[name];
        info.online = info.near = info.hasPos = true;
        info.pos = pos;
        info.seen = now;
    }
    gStatus.clear();
    draw();
}

void tickDetour(void* player) {
    if (gTickOrig) gTickOrig(player);
    if (player && ++gTicks >= 5) {  // 4 veces por segundo
        gTicks = 0;
        scan(player);
    }
}

bool onTouch(const pl::input::TouchEvent& e) {
    std::lock_guard<std::mutex> lock(gMutex);
    const int action = e.action & 0xFF;
    if (!gVisible) {
        gPointer = -1;
        return false;
    }

    if (action == 0 || action == 5) {  // dedo abajo
        const float rh = rowHeight();
        const int total = static_cast<int>(gPlayers.size());
        const float h = rh * (std::clamp(total, 1, gMaxRows) + 2);
        if (gPointer >= 0 && action == 5) return false;
        if (e.x < gX || e.x > gX + panelWidth() || e.y < gY || e.y > gY + h) return false;
        gPointer = e.pointerId;
        gDragTitle = e.y <= gY + rh;
        gLastX = e.x;
        gLastY = e.y;
        gAccum = 0;
        return true;
    }

    if (gPointer < 0 || e.pointerId != gPointer) return false;

    if (action == 2) {  // mover
        if (gDragTitle) {
            gX = std::max(0.f, gX + e.x - gLastX);
            gY = std::max(0.f, gY + e.y - gLastY);
        } else {
            gAccum += gLastY - e.y;
            const int steps = static_cast<int>(gAccum / rowHeight());
            gScroll += steps;
            gAccum -= steps * rowHeight();
        }
        gLastX = e.x;
        gLastY = e.y;
        draw();
        return true;
    }
    if (action == 1 || action == 3 || action == 6) {
        gPointer = -1;
        return true;
    }
    return false;
}

void setVisible(bool on) {
    std::lock_guard<std::mutex> lock(gMutex);
    gVisible = on;
    draw();
}

void installHooks() {
    const std::vector<std::string> patterns{kSigNormalTick, kSigActorIsPlayer, kSigLevelGetRuntimeActorList,
                                            kSigPlayerListPacketRead};
    const auto found = pl::memory::resolveSignatures(patterns, kLibrary);
    auto get = [&](const char* p) -> uintptr_t {
        auto it = found.find(p);
        return it == found.end() ? 0 : it->second;
    };

    const uintptr_t tick = get(kSigNormalTick);
    gIsPlayer = reinterpret_cast<IsPlayerFn>(get(kSigActorIsPlayer));
    gActorList = reinterpret_cast<ActorListFn>(get(kSigLevelGetRuntimeActorList));
    if (!tick || !gIsPlayer || !gActorList) {
        gStatus = "Versión de Minecraft no compatible";
        LOGI("%s", gStatus.c_str());
        return;
    }

    gTickTarget = reinterpret_cast<void*>(tick);
    if (pl::memory::hook(gTickTarget, reinterpret_cast<void*>(tickDetour), reinterpret_cast<void**>(&gTickOrig)) != 0) {
        gTickTarget = nullptr;
        gStatus = "No se pudo enganchar el juego";
        return;
    }

    // Lista de nombres de todo el server. Si falla, el panel sigue con los cercanos.
    if (const uintptr_t read = get(kSigPlayerListPacketRead)) {
        gPacketTarget = reinterpret_cast<void*>(read);
        if (pl::memory::hook(gPacketTarget, reinterpret_cast<void*>(vigiaPlayerListHook), &gPacketOrig) != 0)
            gPacketTarget = nullptr;
    }
    gStatus = "Entra a un mundo o server";
}

}  // namespace

extern "C" __attribute__((used, noinline)) void* vigiaPacketOriginal() { return gPacketOrig; }

// Se llama después de que el juego lee un PlayerListPacket (altas y bajas de jugadores).
extern "C" __attribute__((used, noinline)) void vigiaPacketRead(const void* packet) {
    if (!packet) return;
    const auto address = reinterpret_cast<uintptr_t>(packet);
    const auto begin = *reinterpret_cast<const uintptr_t*>(address + kEntriesBegin);
    const auto end = *reinterpret_cast<const uintptr_t*>(address + kEntriesEnd);
    if (!begin || end < begin || (end - begin) % kEntrySize != 0 || (end - begin) / kEntrySize > 4096) return;

    std::lock_guard<std::mutex> lock(gMutex);
    for (auto entry = begin; entry != end; entry += kEntrySize) {
        if (*reinterpret_cast<const int32_t*>(entry + kEntryVariant) == 1) {  // entró
            const std::string name = readName(reinterpret_cast<const void*>(entry + kEntryName));
            if (name.empty()) continue;
            if (name == gSelf) gPlayers.clear();  // volviste a entrar: lista nueva
            Info& info = gPlayers[name];
            info.online = true;
            info.hasUuid = true;
            std::memcpy(info.uuid.b, reinterpret_cast<const void*>(entry + kEntryUuid), 16);
        } else {  // salió: la entrada solo trae el UUID
            for (auto& [name, info] : gPlayers) {
                if (!info.hasUuid) continue;
                if (std::memcmp(info.uuid.b, reinterpret_cast<const void*>(entry), 16) == 0 ||
                    std::memcmp(info.uuid.b, reinterpret_cast<const void*>(entry + kEntryUuid), 16) == 0)
                    info.online = false;
            }
        }
    }
}

// La función original devuelve su resultado por x8, así que hay que conservarlo.
__asm__(".text\n"
        ".p2align 2\n"
        ".global vigiaPlayerListHook\n"
        ".hidden vigiaPlayerListHook\n"
        ".type vigiaPlayerListHook, %function\n"
        "vigiaPlayerListHook:\n"
        "stp x29, x30, [sp, #-64]!\n"
        "mov x29, sp\n"
        "stp x19, x20, [sp, #16]\n"
        "str x21, [sp, #32]\n"
        "mov x19, x0\n"
        "mov x20, x1\n"
        "mov x21, x8\n"
        "bl vigiaPacketOriginal\n"
        "mov x9, x0\n"
        "mov x0, x19\n"
        "mov x1, x20\n"
        "mov x8, x21\n"
        "blr x9\n"
        "mov x0, x19\n"
        "bl vigiaPacketRead\n"
        "ldr x21, [sp, #32]\n"
        "ldp x19, x20, [sp, #16]\n"
        "ldp x29, x30, [sp], #64\n"
        "ret\n"
        ".size vigiaPlayerListHook, .-vigiaPlayerListHook\n");

class VigiaMod {
public:
    static VigiaMod& instance() {
        static VigiaMod mod;
        return mod;
    }

    bool load(pl::mod::ModContext&) { return true; }

    bool enable(pl::mod::ModContext& context) {
        installHooks();

        ModuleBuilder(kModuleId, "Vigia")
            .description("Jugadores y coordenadas - por erickzgcs")
            .modId(context.id())
            .defaultEnabled(false)
            .config("size", "Tamaño de letra", ConfigType::SliderInt, "28", "16", "48")
            .config("rows", "Filas visibles", ConfigType::SliderInt, "8", "3", "20")
            .onToggle([](std::string_view, bool on) { setVisible(on); })
            .onConfigChanged([](std::string_view, std::string_view key, std::string_view value) {
                const int v = std::atoi(std::string(value).c_str());
                std::lock_guard<std::mutex> lock(gMutex);
                if (key == "size") gTextSize = std::clamp(v, 16, 48);
                if (key == "rows") gMaxRows = std::clamp(v, 3, 20);
                draw();
            })
            .registerModule();

        ButtonBuilder(kButtonId, "Vigia")
            .moduleId(kModuleId)
            .modId(context.id())
            .label("Jugadores")
            .behavior(ButtonBehavior::Toggle)
            .stylePreset(ButtonStylePreset::Accent)
            .onEvent([](std::string_view, ButtonEvent event, float value) {
                if (event != ButtonEvent::StateChanged) return;
                const bool on = value > 0.5f;
                setVisible(on);
                setModuleEnabled(kModuleId, on);
            })
            .registerButton();

        static bool touchRegistered = false;  // no existe forma de quitarlo, se registra una vez
        if (!touchRegistered) {
            pl::input::registerTouchCallback(onTouch);
            touchRegistered = true;
        }
        return true;
    }

    bool disable(pl::mod::ModContext&) {
        setVisible(false);
        unregisterButton(kButtonId);
        unregisterModule(kModuleId);
        if (gTickTarget) pl::memory::unhook(gTickTarget, reinterpret_cast<void*>(tickDetour));
        if (gPacketTarget) pl::memory::unhook(gPacketTarget, reinterpret_cast<void*>(vigiaPlayerListHook));
        gTickTarget = gPacketTarget = nullptr;
        return true;
    }

    bool unload(pl::mod::ModContext&) { return true; }
};

PL_REGISTER_MOD(VigiaMod, VigiaMod::instance())
