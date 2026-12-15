package com.bslx.XueXiMod.shu.technique.release.event;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 有期限的通用事件窗口。同一个归属键同时只保留一个窗口，区间是
 * {@code [startTick, startTick + durationTicks)}。架剑继续用玩家身份做键。
 * 伏棘每次施放使用自己的窗口身份，因此和架剑、以及同一玩家的另一次伏棘互不撤销。
 */
public final class ResponseWindowService {
    private static final ConcurrentHashMap<UUID, Window> WINDOWS = new ConcurrentHashMap<>();

    private ResponseWindowService() {
    }

    /** 开启或替换这个归属的窗口。旧窗口先撤销。 */
    public static void open(UUID ownerId, String windowId, long startTick, int durationTicks,
                            BooleanSupplier active, Runnable onClose) {
        open(ownerId, windowId, null, startTick, durationTicks, active, null, onClose);
    }

    /**
     * 开启或替换这个归属键的窗口。到期和撤销分两个回调。
     * 到期回调收到 true，死亡、离线、换维、停服和被替换收到 false。
     * 真实玩家只用于按人撤销，不参与架剑原来的归属键。
     */
    public static void open(UUID ownerId, String windowId, long startTick, int durationTicks,
                            BooleanSupplier active, Consumer<Boolean> onFinish, Runnable onClose) {
        open(ownerId, windowId, null, startTick, durationTicks, active, onFinish, onClose);
    }

    public static void open(UUID ownerId, String windowId, UUID playerId, long startTick, int durationTicks,
                            BooleanSupplier active, Consumer<Boolean> onFinish, Runnable onClose) {
        if (ownerId == null || windowId == null || windowId.isBlank() || durationTicks <= 0 || active == null) {
            return;
        }
        Window opened = new Window(ownerId, windowId, playerId, startTick, durationTicks, active, onFinish, onClose);
        Window replaced = WINDOWS.put(ownerId, opened);
        if (replaced != null && replaced != opened) {
            replaced.closeOnce(false);
        }
    }

    /** 这个归属的窗口现在是否仍在区间内。到期或失效时会撤销。 */
    public static boolean open(UUID ownerId, long gameTick) {
        return open(ownerId, null, gameTick);
    }

    /** 只检查指定窗口。标识不符时不撤销别人的窗口。 */
    public static boolean open(UUID ownerId, String windowId, long gameTick) {
        Window window = WINDOWS.get(ownerId);
        if (window == null) {
            return false;
        }
        if (windowId != null && !windowId.equals(window.windowId)) {
            return false;
        }
        if (!window.live(gameTick)) {
            close(ownerId, window.expired(gameTick));
            return false;
        }
        return true;
    }

    /** 撤销这个归属的窗口。没有窗口时什么都不做。 */
    public static void close(UUID ownerId) {
        close(ownerId, false);
    }

    /** 按真实玩家撤销其名下仍在表里的窗口。架剑用玩家键，伏棘另记玩家身份。 */
    public static void closeForPlayer(UUID playerId) {
        if (playerId == null || WINDOWS.isEmpty()) {
            return;
        }
        close(playerId, false);
        for (Window window : List.copyOf(WINDOWS.values())) {
            if (playerId.equals(window.playerId)) {
                close(window.ownerId, false);
            }
        }
    }

    private static void close(UUID ownerId, boolean elapsed) {
        if (ownerId == null) {
            return;
        }
        Window window = WINDOWS.remove(ownerId);
        if (window != null) {
            window.closeOnce(elapsed);
        }
    }

    /** 每拍收掉到期或归属失效的窗口。不提前关闭仍在区间内的窗口。 */
    public static void tick(MinecraftServer server) {
        if (server == null || WINDOWS.isEmpty()) {
            return;
        }
        ServerLevel overworld = server.overworld();
        long gameTick = overworld == null ? Long.MIN_VALUE : overworld.getGameTime();
        Iterator<Window> windows = WINDOWS.values().iterator();
        while (windows.hasNext()) {
            Window window = windows.next();
            if (window.live(gameTick)) {
                continue;
            }
            windows.remove();
            window.closeOnce(window.expired(gameTick));
        }
    }

    /** 清掉全部窗口。停止时调用。 */
    public static void clear() {
        for (Window window : WINDOWS.values()) {
            window.closeOnce(false);
        }
        WINDOWS.clear();
    }

    private static final class Window {
        private final UUID ownerId;
        private final String windowId;
        private final UUID playerId;
        private final long startTick;
        private final int durationTicks;
        private final BooleanSupplier active;
        private final Consumer<Boolean> onFinish;
        private final Runnable onClose;
        private boolean closed;

        private Window(UUID ownerId, String windowId, UUID playerId, long startTick, int durationTicks,
                       BooleanSupplier active, Consumer<Boolean> onFinish, Runnable onClose) {
            this.ownerId = ownerId;
            this.windowId = windowId;
            this.playerId = playerId;
            this.startTick = startTick;
            this.durationTicks = durationTicks;
            this.active = active;
            this.onFinish = onFinish;
            this.onClose = onClose;
        }

        private boolean live(long gameTick) {
            if (closed || expired(gameTick)) {
                return false;
            }
            try {
                return active.getAsBoolean();
            } catch (RuntimeException failure) {
                return false;
            }
        }

        private boolean expired(long gameTick) {
            return gameTick < startTick || gameTick >= startTick + durationTicks;
        }

        private void closeOnce(boolean elapsed) {
            if (closed) {
                return;
            }
            closed = true;
            if (onFinish != null) {
                try {
                    onFinish.accept(elapsed);
                } catch (RuntimeException failure) {
                    return;
                }
            }
            if (onClose == null) {
                return;
            }
            try {
                onClose.run();
            } catch (RuntimeException failure) {
                return;
            }
        }
    }
}
