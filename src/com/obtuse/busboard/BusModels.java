package com.obtuse.busboard;

import java.util.ArrayList;
import java.util.List;

public final class BusModels {
    private BusModels() {}

    public static final class StopNode {
        public final String arsId;
        public final String stId;
        public final String name;
        public final boolean isTarget;

        public StopNode(String arsId, String stId, String name, boolean isTarget) {
            this.arsId = arsId;
            this.stId = stId;
            this.name = name;
            this.isTarget = isTarget;
        }
    }

    public static final class RouteArrival {
        public final String routeName;   // e.g. "Route 1" or "Route 2"
        public final int colorHex;
        public int etaSeconds;           // 1st bus ETA in seconds (-1 if none)
        public int secondEtaSeconds;     // 2nd bus ETA in seconds (-1 if none)
        public int stopsAway;            // stops before target stop
        public final List<Float> busPositions = new ArrayList<>(); // all buses on corridor
        public final List<Float> busVelocities = new ArrayList<>(); // stops/sec per bus
        public final List<Float> prevPollPositions = new ArrayList<>();
        public String congestion;        // "여유" / "보통" / "혼잡"
        public String secondCongestion;  // 2nd bus congestion
        public String plateNo1 = "";     // 1st bus license plate
        public String errorMsg = "";     // non-empty if API failed
        public boolean isLowFloor;

        public RouteArrival(String routeName, int colorHex) {
            this.routeName = routeName;
            this.colorHex = colorHex;
            this.etaSeconds = -1;
            this.secondEtaSeconds = -1;
            this.stopsAway = -1;
            this.congestion = "";
            this.secondCongestion = "";
        }

        public void tickOneSecond() {
            if (etaSeconds > 0) {
                etaSeconds--;
            }
            if (secondEtaSeconds > 0) {
                secondEtaSeconds--;
            }
        }

        public void advanceFrame(float dtSec) {
            float decay = (float) Math.exp(-0.22 * dtSec);
            for (int i = 0; i < busPositions.size(); i++) {
                float p = busPositions.get(i);
                float v = (i < busVelocities.size()) ? busVelocities.get(i) : 0.012f;
                v *= decay;
                if (i < busVelocities.size()) {
                    busVelocities.set(i, v);
                }
                // Cap within current segment so it doesn't overshoot the next stop before API confirms
                float segmentCap = (float) Math.floor(p) + 0.95f;
                busPositions.set(i, Math.min(segmentCap, p + v * dtSec));
            }
        }
    }
}
