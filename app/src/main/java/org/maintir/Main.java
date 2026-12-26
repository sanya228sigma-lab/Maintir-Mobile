package org.maintir;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.maintir.debug.FPSCounter;
import org.maintir.engine.*;
import org.maintir.world.Blocks;
import org.maintir.world.Chunk;
import org.maintir.world.CursedWorld;
import org.maintir.world.Explosions;
import org.maintir.world.GameMode;
import org.maintir.world.Inventory;
import org.maintir.world.Pig;
import org.maintir.world.Player;
import org.maintir.world.TerrainGenerator;
import org.maintir.world.Wolf;
import org.maintir.world.World;
import org.maintir.world.WorldSave;

import java.util.function.Consumer;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;

public class Main {

    public enum GameState {
        MENU, WORLDS, WORLD_SETUP, SETTINGS, GAME, PAUSED, DEATH, INVENTORY, CRAFTING, CONSOLE
    }

    private static volatile GameState state = GameState.MENU;

    /** Окно и игрок — нужны мобильному сенсорному управлению. */
    private static Window gameWindow;
    private static Player gamePlayer;
    /** Откуда открыт экран крафта: true — со стола, false — ручной крафт из инвентаря. */
    private static boolean craftingOnTable = false;
    private static boolean escPressedLastFrame = false;
    private static boolean f7PressedLastFrame = false;
    private static boolean pauseClickLastFrame = false;
    private static boolean ePressedLastFrame = false;
    private static boolean inventoryClickLastFrame = false;
    private static boolean consoleKeyPressedLastFrame = false;

    // Инвентарь выживания
    private static final Inventory inventory = new Inventory();

    // Слоты хотбара в творческом режиме (в выживании = первые слоты инвентаря)
    private static final byte[] hotbarBlocks = {1, 2, 3, 4, 5, 6, 7, 8, 9, Blocks.DYNAMITE};
    private static final int HOTBAR_COUNT = hotbarBlocks.length;

    // Текущая игровая сессия
    private static Path currentSaveFolder = null;   // null — новый мир, ещё не сохранялся
    private static String currentWorldName = "Мир";
    private static double saveFlashUntil = 0.0;     // показ "СОХРАНЕНО" в паузе
    private static int selectedSlot = 0;
    private static float fov = 70.0f;
    private static boolean deathClickLastFrame = false;
    private static double modeFlashUntil = 0.0; // показ тоста о смене режима
    private static double lastAutoSave = 0.0;   // время последнего автосохранения
    private static int waterRebuildTick = 0;   // счётчик перестройки меша воды

    /** Переключает режим игры (F7 или кнопка в паузе) и показывает тост. */
    private static void cycleGameMode(Player player) {
        GameMode m = player.getMode().next();
        player.setMode(m);
        System.out.println("[F7] Режим игры: " + m.displayName);
        GameConsole.getInstance().log("Режим игры: " + m.displayName);
        modeFlashUntil = glfwGetTime() + 2.5;
    }

    // =====================================================================
    //  API для сенсорного управления (Android)
    // =====================================================================

    public static GameState getState() {
        return state;
    }

    /** Пауза / продолжение по кнопке на экране. */
    public static void mobileTogglePause() {
        if (state == GameState.GAME || state == GameState.CONSOLE) {
            if (state == GameState.CONSOLE) GameConsole.getInstance().close();
            state = GameState.PAUSED;
            if (gameWindow != null) {
                glfwSetInputMode(gameWindow.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);
            }
            pauseClickLastFrame = true;
            escPressedLastFrame = true;
        } else if (state == GameState.PAUSED) {
            state = GameState.GAME;
            if (gameWindow != null) {
                glfwSetInputMode(gameWindow.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
            }
            escPressedLastFrame = true;
            pauseClickLastFrame = true;
        }
    }

    /** Открыть/закрыть инвентарь по кнопке. */
    public static void mobileToggleInventory() {
        if (state == GameState.GAME) {
            state = GameState.INVENTORY;
            if (gameWindow != null) {
                glfwSetInputMode(gameWindow.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);
            }
            inventoryClickLastFrame = true;
            ePressedLastFrame = false;
        } else if (state == GameState.INVENTORY || state == GameState.CRAFTING) {
            mobileCloseGui();
        }
    }

    /** Закрыть инвентарь/стол крафта и вернуться в игру. */
    public static void mobileCloseGui() {
        if (state == GameState.INVENTORY || state == GameState.CRAFTING) {
            InventoryGui.resetDrag();
            state = GameState.GAME;
            if (gameWindow != null) {
                glfwSetInputMode(gameWindow.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
            }
            escPressedLastFrame = true;
            ePressedLastFrame = false;
        }
    }

    /** Переключение слота хотбара (dir = -1 или +1). */
    public static void mobileCycleSlot(int dir) {
        selectedSlot = Math.floorMod(selectedSlot + dir, HOTBAR_COUNT);
    }

    /** Переключение режима игры (как F7). */
    public static void mobileCycleMode() {
        if (gamePlayer != null) cycleGameMode(gamePlayer);
    }

    /**
     * Системная кнопка «Назад»: пауза, закрытие меню, выход.
     * @return true, если событие обработано игрой.
     */
    public static boolean mobileOnBack() {
        switch (state) {
            case GAME, PAUSED -> {
                mobileTogglePause();
                return true;
            }
            case INVENTORY, CRAFTING -> {
                mobileCloseGui();
                return true;
            }
            case CONSOLE -> {
                GameConsole.getInstance().close();
                state = GameState.GAME;
                if (gameWindow != null) {
                    glfwSetInputMode(gameWindow.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                }
                return true;
            }
            case DEATH, WORLDS, WORLD_SETUP, SETTINGS -> {
                state = GameState.MENU;
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    public static void main(String[] args) {
        GameSettings settings = GameSettings.getInstance();
        Window window = new Window("Maintir Voxel Engine", settings.resolutionWidth, settings.resolutionHeight);
        window.init();
        window.setVsync(settings.vsync);
        window.setMsaaSamples(settings.msaaSamples);

        Camera camera = new Camera();
        camera.position.set(0, 110, 0);
        camera.setSensitivity(settings.mouseSensitivity);

        World world = new World();
        Player player = new Player();
        gameWindow = window;
        gamePlayer = player;

        Matrix4f projection = new Matrix4f();
        Matrix4f view = new Matrix4f();
        Matrix4f viewProj = new Matrix4f();

        Shader shader = new Shader("/shaders/block.vert", "/shaders/block.frag");
        TextureArray textures = new TextureArray(new String[] {
                "/Trava.png",             // 0 трава
                "/kamen_cyka_64p.png",    // 1 камень
                "/pesok_nasok.png",       // 2 песок
                "/Trava_s_naskom.png",    // 3 нарост
                "/dyb.png",               // 4 ствол
                "/listva_64X64.png",      // 5 листва
                "/doski.png",             // 6 доски
                "/Ryda1_cyka_64p.png",    // 7 железная руда
                "/lampa.png",             // 8 лампа
                "/Zemla.png",             // 9 земля
                "/dver_niz.png",          // 10 дверь (низ)
                "/dver_verh.png",         // 11 дверь (верх)
                "/steklo.png",            // 12 стекло
                "/cvetoc.png",            // 13 цветок
                "/Cyxoi_Kyct.png",        // 14 сухой куст
                "/Dinamit.png"            // 15 динамит
        });

        SkyRenderer.init();
        CloudRenderer.init();

        GameConsole console = GameConsole.getInstance();
        console.setCommandHandler(cmd -> executeConsoleCommand(cmd, player, world, camera));

        // Взрывы: логика зарядов -> визуальные эффекты (огонь, дым, гриб, тряска).
        Explosions.get().setListener((x, y, z, radius, nuclear, destroyed) ->
                ExplosionRenderer.get().spawn(x, y, z, radius, nuclear));

        WeatherSystem weather = WeatherSystem.getInstance();
        weather.init();
        weather.setListener(t -> console.log("Погода сменилась на: " + t.displayName));
        console.log("Консоль: клавиша Ё или ~ . Команды — help");

        // --- Вода: свой слой текстуры, рендер и физика ---
        WaterRenderer.init();
        WaterRenderer.setWaterLayer(textures.addLayer("/Voda.png"));
        WaterRenderer.setWaterTexture(textures.textureId());
        Hotbar.setBlockTexture(textures.textureId());

        FPSCounter fpsCounter = new FPSCounter();
        float lastFrame = (float) glfwGetTime();
        float breakCooldown = 0.0f;
        float placeCooldown = 0.0f;

        // Автостарт мира для тестов без кликов: -Dmaintir.autostart=1
        if (System.getProperty("maintir.autostart") != null) {
            MenuRenderer.init();
            String biomeProp = System.getProperty("maintir.biome");
            if (biomeProp != null) MainMenu.selectedBiome = TerrainGenerator.BiomeType.valueOf(biomeProp);
            world.setWorldSettings(MainMenu.worldSeed, MainMenu.selectedBiome);
            world.setRenderDistance(settings.renderDistance);
            world.setDesiredPigs(settings.pigCount);
            world.setDayCycleSpeed(settings.dayCycleSpeed);
            world.preloadArea(camera.position, (status, progress) -> {
                LoadingScreen.render(window.getWidth(), window.getHeight(), status, progress);
                window.update();
            });
            player.spawn(world, 8, 8);
            camera.position.set(player.getPosition().x, player.getEyeY(), player.getPosition().z);
            world.spawnInitialPigs(player.getPosition().x, player.getPosition().z);
            glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
            state = GameState.GAME;
            System.out.println("AUTOSTART OK, chunks=" + world.getLoadedChunksCount());

            // Автотест консоли: -Dmaintir.testcmd="weather rain;wcycle"
            String testCmd = System.getProperty("maintir.testcmd");
            if (testCmd != null) {
                for (String c : testCmd.split(";")) {
                    executeConsoleCommand(c.trim(), player, world, camera);
                }
                System.out.println("TESTCMD DONE, weather=" + weather.getCurrentWeather()
                        + " auto=" + weather.isAutoChange());
            }

            // Отчёт по растениям (для проверки генерации)
        }

        while (!window.shouldClose()) {
            float currentFrame = (float) glfwGetTime();
            float deltaTime = currentFrame - lastFrame;
            lastFrame = currentFrame;

            boolean escPressed = glfwGetKey(window.getHandle(), GLFW_KEY_ESCAPE) == GLFW_PRESS;
            boolean f7Pressed = glfwGetKey(window.getHandle(), GLFW_KEY_F7) == GLFW_PRESS;
            boolean consoleKeyPressed = glfwGetKey(window.getHandle(), GLFW_KEY_GRAVE_ACCENT) == GLFW_PRESS;

            if (f7Pressed && !f7PressedLastFrame) {
                cycleGameMode(player);
            }
            f7PressedLastFrame = f7Pressed;

            if (consoleKeyPressed && !consoleKeyPressedLastFrame) {
                if (state == GameState.GAME || state == GameState.CONSOLE) {
                    console.toggle();
                    if (console.isOpen()) {
                        state = GameState.CONSOLE;
                    } else {
                        state = GameState.GAME;
                        glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    }
                }
            }
            consoleKeyPressedLastFrame = consoleKeyPressed;

            // --- 1. ГЛАВНОЕ МЕНЮ ---
            if (state == GameState.MENU) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);
                MainMenu.MenuAction action = MainMenu.renderMain(window.getHandle(), window.getWidth(), window.getHeight());

                if (action == MainMenu.MenuAction.OPEN_WORLDS) {
                    state = GameState.WORLDS;
                } else if (action == MainMenu.MenuAction.SETTINGS) {
                    state = GameState.SETTINGS;
                } else if (action == MainMenu.MenuAction.EXIT) {
                    glfwSetWindowShouldClose(window.getHandle(), true);
                }
            }
            // --- 2. ВЫБОР СОХРАНЁННОГО МИРА ---
            else if (state == GameState.WORLDS) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);
                MainMenu.MenuAction action = MainMenu.renderWorlds(window.getHandle(), window.getWidth(), window.getHeight());

                if (action == MainMenu.MenuAction.OPEN_WORLD_SETUP) {
                    currentSaveFolder = null;
                    currentWorldName = "Мир " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM HH.mm"));
                    state = GameState.WORLD_SETUP;
                } else if (action == MainMenu.MenuAction.LOAD_WORLD) {
                    loadWorld(window, camera, player, world, MainMenu.selectedWorld);
                } else if (action == MainMenu.MenuAction.BACK) {
                    state = GameState.MENU;
                }
            }
            // --- 3. НАСТРОЙКА НОВОГО МИРА ---
            else if (state == GameState.WORLD_SETUP) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);
                MainMenu.MenuAction action = MainMenu.renderWorldSetup(window.getHandle(), window.getWidth(), window.getHeight());

                if (action == MainMenu.MenuAction.START_GAME) {
                    // Применяем настройки мира (деревья и свиньи генерируются сами)
                    world.setWorldSettings(MainMenu.worldSeed, MainMenu.selectedBiome);
                    world.setRenderDistance(settings.renderDistance);
                    world.setDesiredPigs(settings.pigCount);
            world.setDayCycleSpeed(settings.dayCycleSpeed);
            applySeedAnomalies(world);
            if (world.isCursed()) console.log(CursedWorld.greeting(world.kind()));
                    world.preloadArea(camera.position, (status, progress) -> {
                        LoadingScreen.render(window.getWidth(), window.getHeight(), status, progress);
                        window.update();
                    });
                    // Ставим игрока на поверхность и сбрасываем взгляд
                    player.spawn(world, 8, 8);
                    camera.position.set(player.getPosition().x,
                            player.getEyeY(),
                            player.getPosition().z);
                    camera.yaw = -90.0f;
                    camera.pitch = -15.0f;
                    fov = 70.0f;
                    selectedSlot = 0;
                    inventory.clear();
                    // Заселяем мир свиньями
                    world.spawnInitialPigs(player.getPosition().x, player.getPosition().z);
                    // Новый мир ещё не сохранён: имя придумано при входе в этот экран
                    currentSaveFolder = null;
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                } else if (action == MainMenu.MenuAction.BACK) {
                    state = GameState.WORLDS;
                }
            }
            // --- 3. НАСТРОЙКИ ---
            else if (state == GameState.SETTINGS) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);
                MainMenu.MenuAction action = MainMenu.renderSettings(window.getHandle(), window.getWidth(), window.getHeight());

                if (action == MainMenu.MenuAction.TOGGLE_FULLSCREEN) {
                    window.toggleFullscreen();
                    settings.fullscreen = window.isFullscreen();
                } else if (action == MainMenu.MenuAction.SET_RESOLUTION) {
                    window.setResolution(settings.resolutionWidth, settings.resolutionHeight);
                } else if (action == MainMenu.MenuAction.SET_QUALITY) {
                    applyQualityPreset(settings, window);
                } else if (action == MainMenu.MenuAction.SET_VSYNC) {
                    window.setVsync(settings.vsync);
                } else if (action == MainMenu.MenuAction.SET_MSAA) {
                    window.setMsaaSamples(settings.msaaSamples);
                } else if (action == MainMenu.MenuAction.SET_SENSITIVITY) {
                    camera.setSensitivity(settings.mouseSensitivity);
                } else if (action == MainMenu.MenuAction.SET_SAVE) {
                    settings.save();
                    console.log("Настройки сохранены");
                } else if (action == MainMenu.MenuAction.BACK) {
                    settings.save();
                    state = GameState.MENU;
                }
                if (escPressed && !escPressedLastFrame) {
                    settings.save();
                    state = GameState.MENU;
                }
            }
            // --- 4. ИГРА (+ консоль поверх, мир заморожен) ---
            else if (state == GameState.GAME || state == GameState.CONSOLE) {
                final boolean frozen = state == GameState.CONSOLE;
                final boolean cursed = world.isCursed();
                // Верхняя граница кадра: при просадках до 10 FPS физика всё ещё
                // идёт с правильной скоростью. Раньше было 0.05 — на телефоне
                // персонаж «отставал» от нажатий и дёргался.
                float dt = Math.max(0f, Math.min(deltaTime, 0.1f));
                Vector3f front = camera.getFront();
                if (frozen && escPressed && !escPressedLastFrame) {
                    console.close();
                    state = GameState.GAME;
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    escPressedLastFrame = true;
                }
                if (!frozen) {
                if (escPressed && !escPressedLastFrame) {
                    state = GameState.PAUSED;
                    escPressedLastFrame = true;
                    pauseClickLastFrame = true; // не сработать кликом от стрельбы
                    continue;
                }
                if (glfwGetKey(window.getHandle(), GLFW_KEY_E) == GLFW_PRESS && !ePressedLastFrame) {
                    ePressedLastFrame = true;
                    inventoryClickLastFrame = true;
                    state = GameState.INVENTORY;
                    continue;
                }
                }

                if (!frozen) {
                world.advanceTime(dt); // цикл дня и ночи

                camera.handleMouse(window.getHandle());
                front.set(camera.getFront()); // взгляд обновился — пересчитываем направление

                // Направление движения — по взгляду камеры, но строго горизонтально
                Vector3f flatFront = new Vector3f(front.x, 0, front.z);
                if (flatFront.lengthSquared() < 1e-6f) flatFront.set(0, 0, -1);
                flatFront.normalize();
                // right = cross(front, up), сплющенный
                Vector3f right = new Vector3f(-flatFront.z, 0, flatFront.x);

                player.update(window.getHandle(), dt, world, flatFront, right);
                camera.position.set(player.getPosition().x,
                        player.getEyeY(),
                        player.getPosition().z);
                player.applyViewBob(camera.position, right, settings.viewBobStrength);

                world.update(camera.position);
                world.updatePigs(dt, camera.position);
                world.updateWolves(dt, camera.position, player);
                world.updateDoors(dt);
                Explosions.get().update(dt, world, player);
                ExplosionRenderer.get().update(dt, camera.position);
                for (Explosions.Charge charge : Explosions.get().charges()) {
                    ExplosionRenderer.get().spawnFuse(charge.x + 0.5f, charge.y + 1.02f,
                            charge.z + 0.5f);
                }
                weather.update(dt, camera.position, world);
                world.tickFluids();
                // Перестраиваем меш воды только в изменённых чанках
                if (++waterRebuildTick >= 10) {
                    waterRebuildTick = 0;
                    java.util.List<long[]> dirty = world.fluidStore().takeDirty(6);
                    if (!dirty.isEmpty()) WaterRenderer.rebuild(world.fluidStore(), dirty);
                }

                // Смерть в выживании: переход на экран смерти
                if (player.getMode() == GameMode.SURVIVAL && player.getHp() <= 0) {
                    state = GameState.DEATH;
                    continue;
                }

                // Ломание блоков: ЛКМ (первое нажатие сразу, дальше раз в 0.22 с)
                breakCooldown -= dt;
                boolean lmb = glfwGetMouseButton(window.getHandle(), GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
                if (lmb && breakCooldown <= 0.0f) {
                    // Удар по мобу: волк в прицеле ближе 2.2 — бьём его, а не блок
                    Wolf aimed = world.wolfInAim(camera.position, front, 2.2f);
                    if (aimed != null) {
                        aimed.hurt(); // 3 удара — волка нет
                        breakCooldown = 0.35f;
                    } else {
                        int[] hit = world.raycastBlock(camera.position, front, 7.0f);
                        if (hit != null) {
                            byte brokenId = world.getBlockAt(hit[0], hit[1], hit[2]);
                            if (brokenId != 0 && world.breakBlockDoor(hit[0], hit[1], hit[2])) {
                                if (player.getMode() == GameMode.SURVIVAL) {
                                    byte drop = brokenId;
                                    if (drop == Blocks.DOOR_TOP) drop = Blocks.DOOR_BOTTOM;
                                    inventory.add(drop); // добыча
                                }
                                breakCooldown = 0.22f;
                            } else {
                                breakCooldown = 0.08f;
                            }
                        } else {
                            breakCooldown = 0.08f;
                        }
                    }
                }

                // Постановка блоков: ПКМ (в выживании только из инвентаря)
                placeCooldown -= dt;
                boolean rmb = glfwGetMouseButton(window.getHandle(), GLFW_MOUSE_BUTTON_RIGHT) == GLFW_PRESS;
                if (rmb && placeCooldown <= 0.0f) {
                    if (player.isSitting()) {
                        player.standUp(world);
                        placeCooldown = 0.22f;
                    } else {
                        int[] hit = world.raycastBlock(camera.position, front, 7.0f);
                        if (hit != null) {
                            byte hitId = world.getBlockAt(hit[0], hit[1], hit[2]);
                            if (Blocks.isExplosive(hitId)) {
                                // ПКМ по динамиту поджигает фитиль (блок остаётся на месте).
                                if (Explosions.get().ignite(world, hit[0], hit[1], hit[2])) {
                                    console.log("Фитиль подожжён...");
                                }
                                placeCooldown = 0.3f;
                            } else if (Blocks.isChair(hitId)) {
                                player.sitOn(hit[0], hit[1], hit[2]);
                                placeCooldown = 0.22f;
                            } else if (Blocks.isDoor(hitId)) {
                                world.toggleDoor(hit[0], hit[1], hit[2]);
                                placeCooldown = 0.22f;
                            } else if (hitId == Blocks.TABLE) {
                                // Стол — рабочее место: открыть крафт
                                craftingOnTable = true;
                                state = GameState.CRAFTING;
                                placeCooldown = 0.25f;
                            } else {
                                boolean creative = player.getMode() == GameMode.CREATIVE;
                                byte blockId = creative ? hotbarBlocks[selectedSlot] : inventory.slotId(selectedSlot);
                                boolean haveBlock = blockId > 0;
                                int px = hit[0] + hit[3];
                                int py = hit[1] + hit[4];
                                int pz = hit[2] + hit[5];
                                boolean placed = false;
                                if (haveBlock && !player.intersectsBlock(px, py, pz)) {
                                    if (blockId == Blocks.DOOR_BOTTOM) {
                                        placed = world.placeDoor(px, py, pz, front.x, front.z);
                                    } else if (Blocks.isStairs(blockId)) {
                                        placed = world.placeStairs(px, py, pz,
                                                player.getPosition().x, player.getPosition().z, blockId);
                                    } else {
                                        placed = world.placeBlock(px, py, pz, blockId);
                                    }
                                }
                                if (placed) {
                                    if (!creative) inventory.consumeSlot(selectedSlot);
                                    placeCooldown = 0.22f;
                                } else {
                                    placeCooldown = 0.08f;
                                }
                            }
                        } else {
                            placeCooldown = 0.08f;
                        }
                    }
                }

                // Выбор слота хотбара: клавиши 1-9, 0 и Q, колесо мыши (E открывает инвентарь)
                for (int k = 0; k < HOTBAR_COUNT; k++) {
                    int key = (k == 9) ? GLFW_KEY_0 : GLFW_KEY_1 + k;
                    if (glfwGetKey(window.getHandle(), key) == GLFW_PRESS) selectedSlot = k;
                }
                if (glfwGetKey(window.getHandle(), GLFW_KEY_Q) == GLFW_PRESS) {
                    selectedSlot = (selectedSlot - 1 + HOTBAR_COUNT) % HOTBAR_COUNT;
                    placeCooldown = Math.max(placeCooldown, 0.15f);
                }
                double scroll = window.consumeScroll();
                if (scroll != 0) {
                    int dir = scroll > 0 ? -1 : 1; // колесо вверх — предыдущий слот
                    selectedSlot = Math.floorMod(selectedSlot + dir, HOTBAR_COUNT);
                }
                } // конец блока ввода/симуляции (при открытой консоли мир заморожен)

                // Тряска камеры — только визуальная; на прицел и физику не влияет.
                if (frozen) camera.viewOffset.set(0f, 0f, 0f);
                else camera.viewOffset.set(ExplosionRenderer.get().shakeOffset());

                // Небо и туман меняются со временем суток и погодой
                Vector3f skyColor = world.getSkyColor();
                CursedWorld.Kind kind = world.kind();
                if (kind != CursedWorld.Kind.NORMAL) CursedWorld.tintSky(kind, skyColor);
                float weatherDim = 1.0f - weather.getWeatherIntensity() * 0.3f;
                glClearColor(skyColor.x * weatherDim, skyColor.y * weatherDim, skyColor.z * weatherDim, 1.0f);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);

                shader.use();
                textures.bind();
                shader.setUniform("uTextureArray", 0);

                float fogEnd = world.getRenderDistance() * 30.0f - 10.0f;
                float weatherFog = weather.getFogDensity() * 50.0f;
                shader.setUniform("uFogColor", skyColor);
                float kindFog = weatherFog + CursedWorld.fogBoost(kind) * 90.0f;
                shader.setUniform("uFogStart", Math.max(4.0f, fogEnd * 0.55f - kindFog));
                shader.setUniform("uFogEnd", Math.max(14.0f, fogEnd - kindFog));
                float sunScale = CursedWorld.sunScale(kind);
                shader.setUniform("uSunLevel", world.getSunLevel() * sunScale);
                shader.setUniform("uViewport", (float) window.getWidth(), (float) window.getHeight());
                shader.setUniform("uBrightness", settings.brightness * (1.0f - weather.getWeatherIntensity() * 0.2f));
                shader.setUniform("uGamma", settings.gamma);
                shader.setUniform("uWeird", CursedWorld.blockDistort(kind));
                shader.setUniform("uWeirdTime", (float) glfwGetTime());
                float[] emis = CursedWorld.emissiveColor(kind);
                shader.setUniform("uEmissive", CursedWorld.blockEmissive(kind));
                shader.setUniform("uEmissiveColor", emis[0], emis[1], emis[2]);

                // Лёгкое расширение FOV при беге
                float targetFov = player.isSprinting() ? 78.0f : settings.fov;
                fov += (targetFov - fov) * Math.min(1.0f, dt * 8.0f);

                projection.identity().perspective(
                        (float) Math.toRadians(fov),
                        (float) window.getWidth() / window.getHeight(),
                        0.1f, 1000.0f
                );
                view.set(camera.getViewMatrix());
                viewProj.set(projection).mul(view);

                shader.setUniform("projection", projection);
                shader.setUniform("view", view);
                shader.setUniform("model", new Matrix4f());
                shader.setUniform("lightDir", world.getSunDir());

                // Солнце и луна — до мира, чтобы горы их перекрывали
                float sunVisibility = 1.0f - weather.getWeatherIntensity() * 0.8f;
                SkyRenderer.render(projection, view, camera.position, world.getTimeOfDay(), sunVisibility);

                // Вернуть блочный шейдер и текстуры после sky
                shader.use();
                textures.bind();

                world.render(viewProj);

                // Облака поверх мира (тест глубины активен; горы перекрывают слой)
                CloudRenderer.render(projection, view, camera.position, world.getTimeOfDay(),
                        skyColor, fogEnd * 0.55f, fogEnd, weather.getWeatherIntensity());

                // Погода (дождь, снег, гроза)
                weather.render(projection, view, camera.position);

                // Вода: полупрозрачная поверхность с волнами
                WaterRenderer.render(projection, view, camera.position,
                        skyColor, fogEnd * 0.55f, fogEnd,
                        world.getSunLevel(), world.getLoadedChunksCount());

                // Взрывы: огонь, дым, ударные волны и грибовидное облако
                ExplosionRenderer.get().render(projection, view, camera.position, front);
                shader.use();
                textures.bind();

                // Вспышка молнии — поверх всего, без теста глубины
                if (weather.getLightningFlash() > 0.01f) {
                    float flash = weather.getLightningFlash() * 0.55f;
                    glDisable(GL_DEPTH_TEST);
                    glEnable(GL_BLEND);
                    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
                    MenuRenderer.drawFlatRect(window.getWidth(), window.getHeight(), 0, 0,
                            window.getWidth(), window.getHeight(), flash, flash, flash);
                    glDisable(GL_BLEND);
                    glEnable(GL_DEPTH_TEST);
                }

                // Вернуть блочный шейдер и текстуры после облаков (у них свой шейдер)
                shader.use();
                textures.bind();

                // Двери: динамическая геометрия (анимация открытия). Шейдер/текстуры уже активны.
                DoorRenderer.render(world.activeDoors(), world);

                // Обводка блока, на который смотрит игрок
                int[] look = world.raycastBlock(camera.position, front, 7.0f);
                if (look != null && world.getBlockAt(look[0], look[1], look[2]) != 0) {
                    BlockOutline.draw(look[0], look[1], look[2], camera.getViewMatrix(), projection);
                }

                // Свиньи поверх мира (яркость зависит от времени суток)
                Pig.setDayBrightness(world.getSunLevel());
                Pig.setDistortion(CursedWorld.pigDistortion(kind));
                float[] pt = CursedWorld.pigTint(kind);
                world.renderPigs(camera.getViewMatrix(), projection, camera.position);
                Wolf.setDayBrightness(world.getSunLevel());
                world.renderWolves(camera.getViewMatrix(), projection, camera.position);

                // Хотбар поверх 3D-сцены (+ количества в выживании)
                boolean survival = player.getMode() == GameMode.SURVIVAL;
                if (survival) {
                    Hotbar.render(window.getWidth(), window.getHeight(), selectedSlot,
                            inventory.firstIds(HOTBAR_COUNT), inventory.firstCounts(HOTBAR_COUNT));
                } else {
                    Hotbar.render(window.getWidth(), window.getHeight(), selectedSlot, hotbarBlocks, null);
                }

                // --- HUD ---
                int w = window.getWidth(), h = window.getHeight();
                glDisable(GL_DEPTH_TEST);

                float hudU = org.maintir.engine.UiScale.geometry();
                float hudF = org.maintir.engine.UiScale.get();

                String modeLabel = player.getMode().displayName + " [F7]"
                        + (player.isFlying() ? " | ПОЛЁТ" : "");
                FontRenderer.drawString(modeLabel, 10 * hudU, 10 * hudU, 2.0f * hudF, w, h);

                // Счётчик FPS прямо в игре (заголовка окна на Android нет).
                if (settings.showFps) {
                    String fpsText = FPSCounter.getCurrentFps() + " FPS";
                    FontRenderer.drawString(fpsText,
                            w - FontRenderer.measureWidth(fpsText, 2.0f * hudF) - 10 * hudU, 10 * hudU,
                            2.0f * hudF, w, h);

                    // Диагностика для отладки на телефоне: позиция, опора,
                    // чанки, размер буфера. Показывает, из-за чего «резинит».
                    String dbg = String.format("x=%.1f y=%.1f z=%.1f  %s  чанки=%d  д=%d  %dx%d  %d к/с",
                            player.getPosition().x, player.getPosition().y, player.getPosition().z,
                            player.isOnGround() ? "земля" : "воздух",
                            world.getLoadedChunksCount(), world.getRenderDistance(),
                            w, h, FPSCounter.getCurrentFps());
                    FontRenderer.drawString(dbg, 10 * hudU,
                            10 * hudU + 3.5f * 2.0f * hudF + 4 * hudU, 1.4f * hudF, w, h);
                }

                // Тост-уведомление о смене режима
                if ((float) glfwGetTime() < modeFlashUntil) {
                    String flash = "РЕЖИМ: " + player.getMode().displayName;
                    float fs = 2.4f * hudF;
                    float tw = FontRenderer.measureWidth(flash, fs);
                    float fx = w / 2f - tw / 2f - 16 * hudU;
                    float fy = 8 * hudU;
                    MenuRenderer.drawFlatRect(w, h, fx, fy, tw + 32 * hudU,
                            3.5f * fs + 12 * hudU, 0.0f, 0.0f, 0.0f);
                    FontRenderer.drawString(flash, fx + 16 * hudU, fy + 6 * hudU, fs, w, h);
                }

                if (survival) {
                    // Шкала здоровья над хотбаром (крупнее на телефоне)
                    float barW = Math.min(420 * hudU, w * 0.5f), barH = 16 * hudU;
                    float bx = (w - barW) / 2f;
                    float by = h - (52 + 52) * hudU;
                    MenuRenderer.drawFlatRect(w, h, bx - 2, by - 2, barW + 4, barH + 4, 0.06f, 0.06f, 0.08f);
                    float frac = player.getHp() / Player.MAX_HP;
                    float cr = 0.85f * (1.2f - frac * 0.5f), cg = 0.15f + frac * 0.45f, cb = 0.12f;
                    MenuRenderer.drawFlatRect(w, h, bx, by, barW * frac, barH, cr, cg, cb);
                    String hpText = (int) player.getHp() + " / " + (int) Player.MAX_HP;
                    float hpFs = 1.7f * hudF;
                    FontRenderer.drawString(hpText,
                            bx + barW / 2f - FontRenderer.measureWidth(hpText, hpFs) / 2f,
                            by + (barH - 3.5f * hpFs) / 2f, hpFs, w, h);

                    // Красная вспышка при уроне
                    double since = player.secondsSinceDamage();
                    if (since < 0.45) {
                        Hotbar.drawScreenFade(w, h, 0.8f, 0.05f, 0.05f, (float) (0.38 * (1.0 - since / 0.45)));
                    }
                }

                // Белая вспышка от взрыва — поверх HUD, но под прицелом.
                float blastFlash = ExplosionRenderer.get().getFlash();
                if (!frozen && blastFlash > 0.01f) {
                    Hotbar.drawScreenFade(w, h, 1.0f, 0.96f, 0.82f, Math.min(0.92f, blastFlash));
                }

                // Прицел поверх всего HUD
                if (!frozen) Hotbar.drawCrosshair(w, h);

                glEnable(GL_DEPTH_TEST);

                // Консоль поверх frozen-кадра (мир остаётся видимым)
                if (frozen) console.render(window.getHandle(), w, h, deltaTime);

                if (settings.showFps) {
                    fpsCounter.update(window.getHandle(), "Maintir Voxel Engine");
                }
            }
            // --- 6. ПАУЗА ---
            else if (state == GameState.PAUSED) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);

                if (escPressed && !escPressedLastFrame) {
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                    escPressedLastFrame = true;
                    continue;
                }

                int w = window.getWidth(), h = window.getHeight();
                glClearColor(0.05f, 0.06f, 0.08f, 1.0f);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                glDisable(GL_DEPTH_TEST);
                MenuRenderer.init();

                double[] mx = new double[1], my = new double[1];
                glfwGetCursorPos(window.getHandle(), mx, my);
                float px = (float) mx[0], py = (float) my[0];
                boolean clickNow = glfwGetMouseButton(window.getHandle(), GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
                boolean clicked = clickNow && !pauseClickLastFrame;
                pauseClickLastFrame = clickNow;

                // Панель (масштаб под экран: на телефоне кнопки крупные,
                // иначе по ним не попасть пальцем)
                float u = org.maintir.engine.UiScale.geometry();
                float f = org.maintir.engine.UiScale.get();
                int pad = Math.round(10 * u);
                float titleH = 3.5f * 3.4f * f;
                float gap = Math.round(8 * u);
                int btnCount = 5;
                float bh = Math.round(44 * u);
                float panelW = Math.min(Math.round(520 * u), w - 20);
                float panelH = pad + titleH + gap + btnCount * (bh + gap) + pad;
                if (panelH > h - 16) {
                    bh = Math.max(Math.round(26 * u),
                            (h - 16 - pad - titleH - gap - btnCount * gap) / btnCount);
                    panelH = pad + titleH + gap + btnCount * (bh + gap) + pad;
                }
                float panelX = (w - panelW) / 2f, panelY = (h - panelH) / 2f;
                MenuRenderer.drawFlatRect(w, h, panelX, panelY, panelW, panelH, 0.10f, 0.11f, 0.15f);
                float titleFs = 3.4f * f;
                FontRenderer.drawString("ПАУЗА",
                        panelX + (panelW - FontRenderer.measureWidth("ПАУЗА", titleFs)) / 2f,
                        panelY + pad, titleFs, w, h);

                float bx = panelX + pad, bw = panelW - 2 * pad;
                float by = panelY + pad + titleH + gap;

                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, bh,
                        0.2f, 0.6f, 0.3f, "ПРОДОЛЖИТЬ", clicked)) {
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                }
                by += bh + gap;

                boolean justSaved = (float) glfwGetTime() < saveFlashUntil;
                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, bh,
                        justSaved ? 0.2f : 0.3f, 0.5f, justSaved ? 0.25f : 0.6f,
                        justSaved ? "СОХРАНЕНО!" : "СОХРАНИТЬ МИР", clicked)) {
                    saveCurrentGame(camera, player, world);
                }
                by += bh + gap;

                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, bh,
                        0.7f, 0.35f, 0.2f, "СОХРАНИТЬ И В МЕНЮ", clicked)) {
                    saveCurrentGame(camera, player, world);
                    state = GameState.MENU;
                }
                by += bh + gap;

                // Режим игры: альтернатива F7 (для клавиатур без F-клавиш)
                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, bh,
                        0.3f, 0.4f, 0.6f, "РЕЖИМ: " + player.getMode().displayName, clicked)) {
                    cycleGameMode(player);
                }
                by += bh + gap;

                // Дальность прорисовки: главный рычаг производительности на телефоне.
                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, bh,
                        0.45f, 0.30f, 0.55f, "ДАЛЬНОСТЬ: " + settings.renderDistance, clicked)) {
                    int[] steps = {3, 4, 5, 6, 8};
                    int next = steps[0];
                    for (int i = 0; i < steps.length; i++) {
                        if (steps[i] == settings.renderDistance) {
                            next = steps[(i + 1) % steps.length];
                            break;
                        }
                    }
                    settings.renderDistance = next;
                    world.setRenderDistance(next);
                    settings.save();
                    console.log("Дальность прорисовки: " + next);
                }

                glEnable(GL_DEPTH_TEST);
            }
            // --- 7. ЭКРАН СМЕРТИ ---
            else if (state == GameState.DEATH) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);

                int w = window.getWidth(), h = window.getHeight();
                glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                glDisable(GL_DEPTH_TEST);
                MenuRenderer.init();

                // Тёмный фон с красным оттенком
                MenuRenderer.drawFlatRect(w, h, 0, 0, w, h, 0.15f, 0.02f, 0.02f);

                // Панель (масштаб под экран)
                float du = org.maintir.engine.UiScale.geometry();
                float df = org.maintir.engine.UiScale.get();
                int dpad = Math.round(10 * du);
                float dTitleH = 3.5f * 4.0f * df;
                float dgap = Math.round(10 * du);
                float dbh = Math.round(44 * du);
                float dPanelW = Math.min(Math.round(520 * du), w - 20);
                float dPanelH = dpad + dTitleH + dgap + 2 * (dbh + dgap) + dpad;
                if (dPanelH > h - 16) {
                    dbh = Math.max(Math.round(26 * du), (h - 16 - dpad - dTitleH - dgap - 2 * dgap) / 2);
                    dPanelH = dpad + dTitleH + dgap + 2 * (dbh + dgap) + dpad;
                }
                float dPanelX = (w - dPanelW) / 2f, dPanelY = (h - dPanelH) / 2f;
                MenuRenderer.drawFlatRect(w, h, dPanelX, dPanelY, dPanelW, dPanelH, 0.12f, 0.04f, 0.04f);

                float dTitleFs = 4.0f * df;
                FontRenderer.drawString("ВЫ ПОГИБЛИ",
                        dPanelX + (dPanelW - FontRenderer.measureWidth("ВЫ ПОГИБЛИ", dTitleFs)) / 2f,
                        dPanelY + dpad, dTitleFs, w, h);

                double[] mx = new double[1], my = new double[1];
                glfwGetCursorPos(window.getHandle(), mx, my);
                float px = (float) mx[0], py = (float) my[0];
                boolean clickNow = glfwGetMouseButton(window.getHandle(), GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
                boolean clicked = clickNow && !deathClickLastFrame;
                deathClickLastFrame = clickNow;

                float bx = dPanelX + dpad, bw = dPanelW - 2 * dpad;
                float by = dPanelY + dpad + dTitleH + dgap;

                // Кнопка "ВОЗРОДИТЬСЯ"
                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, dbh,
                        0.3f, 0.6f, 0.2f, "ВОЗРОДИТЬСЯ", clicked)) {
                    player.resetHp();
                    player.spawn(world, (int) Math.floor(player.getPosition().x),
                            (int) Math.floor(player.getPosition().z));
                    camera.position.set(player.getPosition().x, player.getEyeY(), player.getPosition().z);
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                }
                by += dbh + dgap;

                // Кнопка "ВЫЙТИ С СОХРАНЕНИЕМ"
                if (MenuRenderer.drawColorButton(w, h, px, py, bx, by, bw, dbh,
                        0.7f, 0.35f, 0.2f, "ВЫЙТИ С СОХРАНЕНИЕМ", clicked)) {
                    player.resetHp();
                    saveCurrentGame(camera, player, world);
                    state = GameState.MENU;
                }

                glEnable(GL_DEPTH_TEST);
            }
            // --- 7.5 ИНВЕНТАРЬ (клавиша E) ---
            else if (state == GameState.INVENTORY) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);

                boolean eDown = glfwGetKey(window.getHandle(), GLFW_KEY_E) == GLFW_PRESS;
                // Повторный E или ESC закрывает инвентарь
                if ((eDown && !ePressedLastFrame) || (escPressed && !escPressedLastFrame)) {
                    ePressedLastFrame = eDown;
                    escPressedLastFrame = escPressed; // защита от мгновенной паузы в GAME
                    // Стопка «в руке» возвращается в инвентарь, а не пропадает
                    InventoryGui.putBackDrag(inventory);
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                    continue;
                }
                ePressedLastFrame = eDown;

                int w = window.getWidth(), h = window.getHeight();
                glClearColor(0.05f, 0.06f, 0.08f, 1.0f);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                glDisable(GL_DEPTH_TEST);

                double[] mx = new double[1], my = new double[1];
                glfwGetCursorPos(window.getHandle(), mx, my);
                float px = (float) mx[0], py = (float) my[0];
                boolean clickNow = glfwGetMouseButton(window.getHandle(), GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
                boolean clicked = clickNow && !inventoryClickLastFrame;
                boolean released = !clickNow && inventoryClickLastFrame;
                inventoryClickLastFrame = clickNow;

                boolean creative = player.getMode() == GameMode.CREATIVE;
                textures.bind(); // иконки в инвентаре берутся из TextureArray (юнит 0)
                selectedSlot = InventoryGui.render(w, h, px, py, clicked, released, creative,
                        inventory, hotbarBlocks, selectedSlot);
                // Кнопка «КРАФТ РУКАМИ» — переход к ручному меню крафта
                if (InventoryGui.consumeCraftRequest()) {
                    InventoryGui.putBackDrag(inventory);
                    craftingOnTable = false;
                    state = GameState.CRAFTING;
                }
                // Крестик в углу
                if (InventoryGui.consumeCloseRequest()) {
                    InventoryGui.putBackDrag(inventory);
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                }

                glEnable(GL_DEPTH_TEST);
            }
            // --- 7.6 СТОЛ (крафт, ПКМ по столу) ---
            else if (state == GameState.CRAFTING) {
                glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_NORMAL);

                boolean eDown = glfwGetKey(window.getHandle(), GLFW_KEY_E) == GLFW_PRESS;
                // Повторный E или ESC закрывает стол
                if ((eDown && !ePressedLastFrame) || (escPressed && !escPressedLastFrame)) {
                    ePressedLastFrame = eDown;
                    escPressedLastFrame = escPressed; // защита от мгновенной паузы в GAME
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                    continue;
                }
                ePressedLastFrame = eDown;

                int w = window.getWidth(), h = window.getHeight();
                glClearColor(0.05f, 0.06f, 0.08f, 1.0f);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                glDisable(GL_DEPTH_TEST);

                double[] mx = new double[1], my = new double[1];
                glfwGetCursorPos(window.getHandle(), mx, my);
                float px = (float) mx[0], py = (float) my[0];
                boolean clickNow = glfwGetMouseButton(window.getHandle(), GLFW_MOUSE_BUTTON_LEFT) == GLFW_PRESS;
                boolean clicked = clickNow && !inventoryClickLastFrame;
                inventoryClickLastFrame = clickNow;

                textures.bind(); // иконки стола берутся из TextureArray (юнит 0)
                CraftingGui.render(w, h, px, py, clicked, inventory, craftingOnTable);
                if (CraftingGui.consumeCloseRequest()) {
                    glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
                    state = GameState.GAME;
                }

                glEnable(GL_DEPTH_TEST);
            }

            escPressedLastFrame = escPressed;
            ePressedLastFrame = glfwGetKey(window.getHandle(), GLFW_KEY_E) == GLFW_PRESS;
            window.update();

            // Шёпоты аномального мира
            if (state == GameState.GAME && !frozenWorld) {
                maybeWhisper(world);
            }

            // Автосохранение раз в минуту (если включено в настройках)
            if (settings.autoSave && state == GameState.GAME && currentSaveFolder != null) {
                if (glfwGetTime() - lastAutoSave > 60.0) {
                    lastAutoSave = glfwGetTime();
                    saveCurrentGame(camera, player, world);
                    console.log("Автосохранение выполнено");
                }
            }
        }

        LoadingScreen.cleanup();
        Pig.cleanupAssets();
        Wolf.cleanupAssets();
        SkyRenderer.cleanup();
        CloudRenderer.cleanup();
        WaterRenderer.cleanup();
        ExplosionRenderer.get().cleanup();
        weather.cleanup();
        textures.cleanup();
        window.cleanup();
    }

    /** Загружает сохранённый мир по индексу в кэше MainMenu.savesCache. */
    private static void loadWorld(Window window, Camera camera, Player player, World world, int index) {
        if (index < 0 || index >= MainMenu.savesCache.size()) return;
        WorldSave.Meta meta = MainMenu.savesCache.get(index);
        try {
            WorldSave.Loaded loaded = WorldSave.load(meta.folder);

            // Сначала настройки (сбрасывают overrides), потом правки блоков из файла
            world.setWorldSettings(meta.seed, TerrainGenerator.BiomeType.valueOf(meta.biome));
            world.setRenderDistance(meta.renderDistance);
            world.setDayCycleSpeed(GameSettings.getInstance().dayCycleSpeed);
            applySeedAnomalies(world);
            if (meta.pigCount > 0) world.setDesiredPigs(meta.pigCount);
            world.importOverrides(loaded.overrides);
            world.scanDoorsFromOverrides(); // восстановить двери из сохранённых правок
            world.setTimeOfDay(meta.timeOfDay);

            player.setPosition(meta.px, meta.py, meta.pz);
            camera.position.set(player.getPosition().x, player.getEyeY(), player.getPosition().z);
            camera.yaw = meta.yaw;
            camera.pitch = meta.pitch;
            fov = 70.0f;
            selectedSlot = Math.floorMod(meta.selectedSlot, HOTBAR_COUNT);
            inventory.clear();

            // Восстанавливаем режим игры (старые миры — CREATIVE)
            try {
                player.setMode(GameMode.valueOf(meta.gameMode));
            } catch (Exception e) {
                player.setMode(GameMode.CREATIVE);
            }

            world.preloadArea(camera.position, (status, progress) -> {
                LoadingScreen.render(window.getWidth(), window.getHeight(), status, progress);
                window.update();
            });
            world.spawnInitialPigs(meta.px, meta.pz);

            currentSaveFolder = meta.folder;
            currentWorldName = meta.name;

            glfwSetInputMode(window.getHandle(), GLFW_CURSOR, GLFW_CURSOR_DISABLED);
            state = GameState.GAME;
        } catch (Exception e) {
            System.err.println("Не удалось загрузить мир: " + e.getMessage());
        }
    }

    private static boolean frozenWorld = false;
    private static double nextWhisper = 0.0;
    private static final java.util.Random WHISPER_RND = new java.util.Random();

    /** Применяет аномалии особого сида: небо, свет, туман, скорость суток, поголовье. */
    private static void applySeedAnomalies(World world) {
        CursedWorld.Kind kind = world.kind();
        SkyRenderer.setCursed(kind == CursedWorld.Kind.CURSED);
        if (kind == CursedWorld.Kind.NORMAL) return;
        GameSettings st = GameSettings.getInstance();
        float scale = CursedWorld.dayScale(kind);
        world.setDayCycleSpeed(st.dayCycleSpeed * scale);
        Float fixed = CursedWorld.fixedTimeOfDay(kind);
        if (fixed != null) world.setTimeOfDay(fixed);
        world.setDesiredPigs((int) (st.pigCount * CursedWorld.pigPopulation(kind)));
    }

    /** Изредка worlds шепчет в консоль — только в аномальных мирах. */
    private static void maybeWhisper(World world) {
        CursedWorld.Kind kind = world.kind();
        if (kind == CursedWorld.Kind.NORMAL) return;
        double now = glfwGetTime();
        if (now < nextWhisper) return;
        nextWhisper = now + CursedWorld.whisperInterval(kind)
                + WHISPER_RND.nextFloat() * 8.0;
        String w = CursedWorld.whisper(kind, WHISPER_RND);
        if (w != null) GameConsole.getInstance().log(w);
    }

    /** Раскладывает пресет качества на конкретные параметры графики. */
    private static void applyQualityPreset(GameSettings s, Window window) {
        switch (s.quality) {
            case LOW -> {
                s.msaaSamples = 0;
                s.anisotropicFiltering = 0;
                s.cloudDensity = 0.2f;
                s.viewBobStrength = 0.5f;
            }
            case MEDIUM -> {
                s.msaaSamples = 2;
                s.anisotropicFiltering = 4;
                s.cloudDensity = 0.5f;
                s.viewBobStrength = 1.0f;
            }
            case HIGH -> {
                s.msaaSamples = 4;
                s.anisotropicFiltering = 8;
                s.cloudDensity = 0.7f;
                s.viewBobStrength = 1.0f;
            }
            case ULTRA -> {
                s.msaaSamples = 8;
                s.anisotropicFiltering = 16;
                s.cloudDensity = 1.0f;
                s.viewBobStrength = 1.5f;
            }
        }
        s.vsync = s.quality != GameSettings.QualityPreset.ULTRA;
        window.setVsync(s.vsync);
        window.setMsaaSamples(s.msaaSamples);
    }

    /** Сохраняет текущую сессию в папку мира. */
    private static void saveCurrentGame(Camera camera, Player player, World world) {
        try {
            WorldSave.Meta m = new WorldSave.Meta();
            m.name = currentWorldName;
            m.seed = world.getSeed();
            m.biome = world.getBiome().name();
            m.treeDensityPercent = 100;
            m.renderDistance = world.getRenderDistance();
            m.pigCount = world.getDesiredPigs();
            m.timeOfDay = world.getTimeOfDay();
            Vector3f p = player.getPosition();
            m.px = p.x;
            m.py = p.y;
            m.pz = p.z;
            m.yaw = camera.yaw;
            m.pitch = camera.pitch;
            m.selectedSlot = selectedSlot;
            m.gameMode = player.getMode().name();

            currentSaveFolder = WorldSave.saveTo(currentSaveFolder, m, world.exportOverrides());
            saveFlashUntil = glfwGetTime() + 2.5;
        } catch (Exception e) {
            System.err.println("Не удалось сохранить мир: " + e.getMessage());
        }
    }

    /** Точка взрыва для консоли: явные координаты -> прицел -> земля впереди. */
    private static float[] explosionPoint(String[] parts, World world, Player player,
                                          Camera camera, float maxRay) {
        if (parts.length >= 4) {
            try {
                return new float[]{Float.parseFloat(parts[1]), Float.parseFloat(parts[2]),
                        Float.parseFloat(parts[3])};
            } catch (NumberFormatException ignored) { }
        }
        int[] hit = world.raycastBlock(camera.position, camera.getFront(), maxRay);
        if (hit != null) return new float[]{hit[0] + 0.5f, hit[1] + 0.5f, hit[2] + 0.5f};

        // Взгляд в небо: кладём заряд на землю в 38 блоках по направлению взгляда.
        Vector3f base = player.getPosition();
        Vector3f front = camera.getFront();
        float len = (float) Math.sqrt(front.x * front.x + front.z * front.z);
        if (len < 1e-4f) return new float[]{base.x, base.y, base.z};
        int tx = (int) Math.floor(base.x + front.x / len * 38f);
        int tz = (int) Math.floor(base.z + front.z / len * 38f);
        for (int y = Chunk.SIZE_Y - 1; y > 0; y--) {
            if (world.getBlockAt(tx, y, tz) != 0) return new float[]{tx + 0.5f, y + 0.5f, tz + 0.5f};
        }
        return new float[]{tx + 0.5f, base.y, tz + 0.5f};
    }

    private static void executeConsoleCommand(String cmd, Player player, World world, Camera camera) {
        GameConsole console = GameConsole.getInstance();
        String[] parts = cmd.split("\\s+");
        String command = parts[0].toLowerCase();

        switch (command) {
            // Списка команд нет. Только надпись.
            case "help": case "pomogite": case "pomogi": case "spravka": case "?":
                console.showScare("НИКТО ТЕБЕ НЕ ПОМОЖЕТ");
                break;
            case "tp":
                if (parts.length >= 4) {
                    try {
                        float x = Float.parseFloat(parts[1]);
                        float y = Float.parseFloat(parts[2]);
                        float z = Float.parseFloat(parts[3]);
                        player.setPosition(x, y, z);
                        console.log("Телепорт на " + x + ", " + y + ", " + z);
                    } catch (NumberFormatException e) {
                        console.log("Использование: tp <x> <y> <z>");
                    }
                } else {
                    console.log("Использование: tp <x> <y> <z>");
                }
                break;
            case "give":
                if (parts.length >= 2) {
                    try {
                        int blockId = Integer.parseInt(parts[1]);
                        int count = parts.length >= 3 ? Math.max(1, Integer.parseInt(parts[2])) : 1;
                        if (blockId <= 0 || blockId > 255) {
                            console.log("ID блока должен быть 1..255");
                        } else {
                            byte id = (byte) blockId;
                            for (int i = 0; i < count; i++) inventory.add(id);
                            console.log("Дано " + count + "x " + Blocks.name(id)
                                    + " (" + id + ")");
                        }
                    } catch (NumberFormatException e) {
                        console.log("Использование: give <id> [count]");
                    }
                } else {
                    console.log("Использование: give <id> [count]");
                }
                break;
            case "time":
                if (parts.length >= 2) {
                    try {
                        float t = Float.parseFloat(parts[1]);
                        world.setTimeOfDay(t);
                        console.log("Время установлено: " + t);
                    } catch (NumberFormatException e) {
                        console.log("Использование: time <0.0-1.0>");
                    }
                } else {
                    console.log("Текущее время: " + world.getTimeOfDay());
                }
                break;
            case "god":
                console.log("Режим бога: " + (player.getMode() == GameMode.CREATIVE ? "ВКЛ" : "ВЫКЛ"));
                break;
            case "fps":
                console.log("FPS: " + FPSCounter.getCurrentFps());
                break;
            case "clear":
                console.clear();
                break;
            case "settings":
                GameSettings s = GameSettings.getInstance();
                console.log("Настройки: дальность=" + s.renderDistance + ", качество=" + s.quality.displayName);
                break;
            case "seed":
                console.log("Сид мира: " + world.getSeed());
                break;
            case "pos":
                Vector3f p = player.getPosition();
                console.log("Позиция: " + String.format("%.1f, %.1f, %.1f", p.x, p.y, p.z));
                break;
            case "heal":
                player.resetHp();
                console.log("Здоровье восстановлено");
                break;
            case "kill":
                player.setHp(0);
                console.log("Вы погибли");
                break;
            case "boom": case "vzryv": {
                // Взрыв перед игроком: boom [x y z]
                float[] bp = explosionPoint(parts, world, player, camera, 40.0f);
                Explosions.get().trigger(world, player, bp[0], bp[1], bp[2], Explosions.Kind.DYNAMITE);
                console.log("БУМ!");
                break;
            }
            case "nuke": case "bomb": {
                // Ядерный заряд: огромный кратер и грибовидное облако. nuke [x y z]
                float[] bp = explosionPoint(parts, world, player, camera, 60.0f);
                Explosions.get().trigger(world, player, bp[0], bp[1], bp[2], Explosions.Kind.NUCLEAR);
                console.log("...");
                break;
            }
            case "fly":
                if (player.getMode() == GameMode.CREATIVE) {
                    player.setFlying(!player.isFlying());
                    console.log("Полёт: " + (player.isFlying() ? "ВКЛ" : "ВЫКЛ"));
                } else {
                    console.log("Полёт доступен только в творческом режиме");
                }
                break;
            case "walk":
                player.setFlying(false);
                console.log("Полёт выключен");
                break;
            case "weather": {
                WeatherSystem w = WeatherSystem.getInstance();
                if (parts.length >= 2) {
                    try {
                        WeatherSystem.WeatherType type = WeatherSystem.WeatherType.valueOf(parts[1].toUpperCase());
                        w.setWeather(type);
                        console.log("Погода: " + type.displayName);
                    } catch (IllegalArgumentException e) {
                        console.log("Погода: clear, rain, snow, thunder, fog");
                    }
                } else {
                    console.log("Погода: " + w.getCurrentWeather().displayName
                            + " (" + Math.round(w.getWeatherIntensity() * 100) + "%)");
                }
                break;
            }
            case "wcycle": {
                WeatherSystem w2 = WeatherSystem.getInstance();
                w2.setAutoChange(!w2.isAutoChange());
                console.log("Смена погоды: " + (w2.isAutoChange() ? "вкл" : "выкл"));
                break;
            }
            case "daycycle": {
                GameSettings s2 = GameSettings.getInstance();
                s2.dayCycleSpeed = s2.dayCycleSpeed >= 5.0f ? 0.5f : s2.dayCycleSpeed + 0.5f;
                world.setDayCycleSpeed(s2.dayCycleSpeed);
                console.log("Скорость дня: " + s2.dayCycleSpeed + "x");
                break;
            }
            case "rd": {
                GameSettings s3 = GameSettings.getInstance();
                s3.renderDistance = s3.renderDistance >= 16 ? 3 : s3.renderDistance + 1;
                world.setRenderDistance(s3.renderDistance);
                console.log("Дальность прорисовки: " + s3.renderDistance);
                break;
            }
            default:
                console.log("Неизвестная команда: " + command + ". Введите 'help' для списка команд.");
        }
    }
}
