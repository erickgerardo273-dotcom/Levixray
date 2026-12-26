# Arma el codigo de LevixrayV2 en la carpeta proj/
import pathlib, subprocess, base64, io, tarfile

y = subprocess.check_output(['git', 'show', 'dffc81241bc99932f24c4edfebb1705ed61e985b:.github/workflows/main.yml']).decode()
b64 = y.split("<<'PACK_EOF'\n")[1].split('PACK_EOF')[0]
tarfile.open(fileobj=io.BytesIO(base64.b64decode(''.join(b64.split()))), mode='r:gz').extractall('proj')
src = pathlib.Path('proj/xray.cpp')
s = src.read_text()

def sub(a, b):
    global s
    assert a in s, a
    s = s.replace(a, b, 1)

# Cofres, shulkers y barriles
sub('Debris, OreCount };', 'Debris, Chest, EnderChest, Shulker, Barrel, OreCount };')
sub('{"debris", "Escombros antiguos", 0xFFB8795E},', '{"debris", "Escombros antiguos", 0xFFB8795E},\n    {"chest", "Cofres", 0xFFFF9F1C}, {"enderchest", "Cofres de Ender", 0xFF00FFB3},\n    {"shulker", "Shulkers", 0xFFE83BFF}, {"barrel", "Barriles", 0xFFC9A26B},')
sub('if (name.find("_ore") == std::string::npos) return -1;', 'if (name.find("shulker_box") != std::string::npos) return Shulker;\n    if (name.find("ender_chest") != std::string::npos) return EnderChest;\n    if (name.ends_with("chest")) return Chest;\n    if (name.ends_with(":barrel")) return Barrel;\n    if (name.find("_ore") == std::string::npos) return -1;')
# Arranca apagado: solo el boton enciende
sub('.onToggle([](std::string_view, bool enabled) { setEnabled(enabled); })', '.onToggle([](std::string_view, bool enabled) { if (!enabled) setEnabled(false); })')
sub('o el interruptor del módulo.', '.')

# Jugadores con trazo rojo
sub('std::atomic<bool> gSettingUi{false};', 'std::atomic<bool> gSettingUi{false};\nstd::atomic<bool> gShowPlayers{true};')
sub('void tickDetour(void* actor) {', '''std::vector<Vec3f> gPlayers;
using ActorListFn = std::vector<void*> (*)(void*);
using IsPlayerFn = bool (*)(void*);
ActorListFn s_actorList = nullptr;
IsPlayerFn s_isPlayer = nullptr;

void scanPlayers(void* self) {
    std::vector<Vec3f> found;
    const uintptr_t base = reinterpret_cast<uintptr_t>(self);
    const uintptr_t level = *reinterpret_cast<uintptr_t*>(base + 0x1F0);
    if (gShowPlayers.load() && s_actorList && s_isPlayer && level > 0x1000) {
        const uintptr_t dim = *reinterpret_cast<uintptr_t*>(base + kActorDimension);
        for (void* a : s_actorList(reinterpret_cast<void*>(level))) {
            if (!a || a == self || !s_isPlayer(a)) continue;
            const uintptr_t other = reinterpret_cast<uintptr_t>(a);
            if (*reinterpret_cast<uintptr_t*>(other + kActorDimension) != dim) continue;
            const uintptr_t svc = *reinterpret_cast<uintptr_t*>(other + kActorStateVector);
            if (svc > 0x1000) found.push_back(*reinterpret_cast<Vec3f*>(svc));
        }
    }
    std::lock_guard<std::mutex> lock(gMutex);
    gPlayers.swap(found);
}

void tickDetour(void* actor) {''')
sub('    scanTick(actor);\n', '    scanTick(actor);\n    scanPlayers(actor);\n')

# Dibujo
sub('    if (local.empty()) return;\n', '''    std::vector<Vec3f> players;
    {
        std::lock_guard<std::mutex> lock(gMutex);
        players = gPlayers;
    }
    if (local.empty() && players.empty()) return;
''')
sub('        s_renderMesh(screenContext, tessellator, material, pad);\n    }\n', '''        s_renderMesh(screenContext, tessellator, material, pad);
    }

    if (gShowPlayers.load() && !players.empty()) {
        s_tessBegin(tessellator, nullptr, 4, 0, 0);
        s_tessColor(tessellator, 1.0f, 0.0f, 0.0f, 1.0f);
        for (const auto& p : players) {
            const float x0 = p.x - 0.3f - camX, x1 = p.x + 0.3f - camX;
            const float y0 = p.y - 1.62f - camY, y1 = p.y + 0.18f - camY;
            const float z0 = p.z - 0.3f - camZ, z1 = p.z + 0.3f - camZ;
            const float cx[8] = {x0, x1, x0, x1, x0, x1, x0, x1};
            const float cy[8] = {y0, y0, y0, y0, y1, y1, y1, y1};
            const float cz[8] = {z0, z0, z1, z1, z0, z0, z1, z1};
            for (const auto& edge : kEdges) {
                s_tessVertex(tessellator, cx[edge[0]], cy[edge[0]], cz[edge[0]]);
                s_tessVertex(tessellator, cx[edge[1]], cy[edge[1]], cz[edge[1]]);
            }
        }
        char pad[0x58];
        std::memset(pad, 0, sizeof(pad));
        s_renderMesh(screenContext, tessellator, material, pad);
    }
''')

# Buscar las funciones del juego (si fallan, el resto sigue funcionando)
sub('    s_tessBegin = reinterpret_cast<Tessellator_begin_t>(tb);', '''    const std::string sigList = "? ? ? F9 ? ? ? ? ? ? ? F9 ? ? ? B4 ? ? ? 39 ? ? ? 36 ? ? ? F9 C0 03 5F D6 ? ? ? ? ? ? ? 52 ? ? ? F9 ? ? ? 72 ? ? ? B9 ? ? ? F9";
    const std::string sigPlayer = "? ? ? F9 ? ? ? 52 ? ? ? 72 ? ? ? A9 08 01 0B CB ? ? ? D3 ? ? ? 51 0C 01 0A 8A ? ? ? B9 6B 0D 0C 8B ? ? ? F9 ? ? ? F9 ? ? ? B1 ? ? ? 54 8B 15 0B 8B ? ? ? B9 BF 01 0A 6B ? ? ? 54 ? ? ? F9 7F 01 09 EB";
    const auto extra = pl::memory::resolveSignatures(std::vector<std::string>{sigList, sigPlayer}, kLibrary);
    if (auto it = extra.find(sigList); it != extra.end()) s_actorList = reinterpret_cast<ActorListFn>(it->second);
    if (auto it = extra.find(sigPlayer); it != extra.end()) s_isPlayer = reinterpret_cast<IsPlayerFn>(it->second);
    s_tessBegin = reinterpret_cast<Tessellator_begin_t>(tb);''')

# Opcion en los ajustes
sub('    for (int i = 0; i < OreCount; ++i) {\n        b.node(toggleNode(', '    b.node(toggleNode("players", "Mostrar Jugadores (rojo)", gShowPlayers.load(), "minerales"));\n    for (int i = 0; i < OreCount; ++i) {\n        b.node(toggleNode(')
sub('if (key == "radius")', 'if (key == "players") gShowPlayers = parseBool(value);\n    else if (key == "radius")')
sub('{"maxMarkers", C.maxMarkers.load()},', '{"maxMarkers", C.maxMarkers.load()},\n        {"players", gShowPlayers.load()},')
sub('    C.radius = std::clamp(j.value', '    gShowPlayers = j.value("players", true);\n    C.radius = std::clamp(j.value')
sub('"Qué minerales ver y de qué color"', '"Minerales, cofres, shulkers y jugadores"')
sub('        gMarkers.clear();\n        gScanning = false;\n    }\n}', '        gMarkers.clear();\n        gPlayers.clear();\n        gScanning = false;\n    }\n}')
src.write_text(s)
for f in ('proj/xray.cpp', 'proj/xmake.lua', 'proj/package_levipack.py'):
    p = pathlib.Path(f)
    p.write_text(p.read_text().replace('XrayLevi', 'LevixrayV2'))
