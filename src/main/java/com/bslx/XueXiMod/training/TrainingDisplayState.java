package com.bslx.XueXiMod.training;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 头顶文字和 HUD 共用的纯状态。生产客户端接收端直接调用这些判断。 */
public final class TrainingDisplayState {
    public static final int HEAD_TICKS = 50;
    public static final int HUD_TICKS = 15 * 20;

    private TrainingDisplayState() {
    }

    public static final class Head {
        private final Map<UUID, Visible> reports = new LinkedHashMap<>();
        private int session = 1;

        public boolean accept(UUID viewerId, UUID dummyUuid, String dimension, long revision, String line, int tick) {
            if (viewerId == null || dummyUuid == null || dimension == null || line == null || line.isBlank()) {
                return false;
            }
            Visible current = this.reports.get(dummyUuid);
            if (current != null && current.session == this.session && viewerId.equals(current.viewerId)
                    && dimension.equals(current.dimension) && revision <= current.revision) {
                return false;
            }
            this.reports.put(dummyUuid, new Visible(this.session, viewerId, dimension, revision, line, tick));
            return true;
        }

        public String line(UUID viewerId, UUID dummyUuid, String dimension, int tick) {
            Visible shown = this.reports.get(dummyUuid);
            if (shown == null || shown.session != this.session || !viewerId.equals(shown.viewerId)
                    || !dimension.equals(shown.dimension) || tick - shown.tick > HEAD_TICKS) {
                return "";
            }
            return shown.line;
        }

        public void nextSession() {
            this.session++;
            this.reports.clear();
        }

        private record Visible(int session, UUID viewerId, String dimension, long revision, String line, int tick) {
        }
    }

    public static final class Hud {
        private final Map<UUID, Reading> readings = new LinkedHashMap<>();
        private int session = 1;
        private long localOrder;

        public boolean accept(UUID dummyUuid, String dimension, long revision, double perSecond, int tick) {
            if (dummyUuid == null || dimension == null || !Double.isFinite(perSecond) || perSecond <= 0.0D) {
                return false;
            }
            Reading current = this.readings.get(dummyUuid);
            if (current != null && current.session == this.session && dimension.equals(current.dimension)
                    && revision <= current.revision) {
                return false;
            }
            this.readings.put(dummyUuid, new Reading(this.session, dimension, revision, ++this.localOrder, perSecond, tick));
            return true;
        }

        public double current(int tick) {
            this.expire(tick);
            Reading latest = null;
            for (Reading reading : this.readings.values()) {
                if (reading.session == this.session && (latest == null || reading.localOrder > latest.localOrder)) {
                    latest = reading;
                }
            }
            return latest == null ? 0.0D : latest.value;
        }

        public void nextSession() {
            this.session++;
            this.readings.clear();
        }

        public void forget(UUID dummyUuid) {
            if (dummyUuid != null) {
                this.readings.remove(dummyUuid);
            }
        }

        private void expire(int tick) {
            Iterator<Reading> iterator = this.readings.values().iterator();
            while (iterator.hasNext()) {
                Reading reading = iterator.next();
                if (reading.session != this.session || tick - reading.tick > HUD_TICKS) {
                    iterator.remove();
                }
            }
        }

        private record Reading(int session, String dimension, long revision, long localOrder, double value, int tick) {
        }
    }
}
