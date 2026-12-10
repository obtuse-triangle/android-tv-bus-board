package com.obtuse.busboard;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class BusApiClient {
    // Configurable target stop, routes, and corridor radius (stops before/after target)
    public static String TARGET_ARS_ID = "";
    public static String ROUTE_ID_5517 = "";
    public static String ROUTE_ID_651 = "";
    public static int CORRIDOR_RADIUS = 3;
    private static final String SERVICE_KEY = Secrets.SERVICE_KEY;

    private static final Map<String, Integer> stIdToIndex = new HashMap<>();
    public static final List<BusModels.StopNode> branch2Stops = new ArrayList<>();
    public static int dynamicMergeIndex = -1;

    private BusApiClient() {}

    public static void fetchArrivals(List<BusModels.StopNode> stops,
                                     BusModels.RouteArrival r5517,
                                     BusModels.RouteArrival r651) {
        if (SERVICE_KEY == null || SERVICE_KEY.isEmpty()) {
            r5517.errorMsg = "API 키 미설정";
            r651.errorMsg = "API 키 미설정";
            return;
        }
        if (TARGET_ARS_ID.isEmpty() || ROUTE_ID_5517.isEmpty() || ROUTE_ID_651.isEmpty()) {
            r5517.errorMsg = "정류장/노선 미설정";
            r651.errorMsg = "정류장/노선 미설정";
            return;
        }
        boolean needStops = stops.isEmpty();
        List<BusModels.StopNode> r2All = needStops ? new ArrayList<>() : null;
        fetchRouteArrival(ROUTE_ID_5517, r5517, needStops ? stops : null, null);
        fetchRouteArrival(ROUTE_ID_651, r651, null, r2All);
        if (needStops && !stops.isEmpty() && r2All != null && !r2All.isEmpty()) {
            computeDynamicBranch(stops, r2All);
        }
        fetchBusPositions(ROUTE_ID_5517, r5517, stops.size());
        fetchBusPositions(ROUTE_ID_651, r651, stops.size());
    }

    private static void computeDynamicBranch(List<BusModels.StopNode> r1Corridor, List<BusModels.StopNode> r2All) {
        int r2Target = -1;
        for (int i = 0; i < r2All.size(); i++) {
            if (TARGET_ARS_ID.equals(r2All.get(i).arsId)) {
                r2Target = i;
                break;
            }
        }
        int r1Target = -1;
        for (int i = 0; i < r1Corridor.size(); i++) {
            if (r1Corridor.get(i).isTarget) {
                r1Target = i;
                break;
            }
        }
        if (r1Target < 0 || r2Target < 0) return;

        // Walk backwards from target to find the first diverging stop
        int merge = r1Target;
        int i1 = r1Target - 1;
        int i2 = r2Target - 1;
        while (i1 >= 0 && i2 >= 0 && r1Corridor.get(i1).arsId.equals(r2All.get(i2).arsId)) {
            merge = i1;
            i1--;
            i2--;
        }
        if (merge > 0 && i2 >= 0) {
            dynamicMergeIndex = merge;
            branch2Stops.clear();
            int count = merge;
            int start2 = Math.max(0, i2 - count + 1);
            for (int k = start2; k <= i2; k++) {
                BusModels.StopNode node = r2All.get(k);
                branch2Stops.add(node);
                stIdToIndex.put(node.stId, k - start2);
            }
        } else {
            dynamicMergeIndex = -1;
            branch2Stops.clear();
        }
    }

    private static void fetchBusPositions(String busRouteId, BusModels.RouteArrival target, int stopCount) {
        try {
            String urlStr = "http://ws.bus.go.kr/api/rest/buspos/getBusPosByRtid?serviceKey="
                    + SERVICE_KEY + "&busRouteId=" + busRouteId;
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);
            int code = conn.getResponseCode();
            if (code != 200) {
                target.errorMsg = "위치 API HTTP " + code;
                conn.disconnect();
                return;
            }
            try (InputStream is = conn.getInputStream()) {
                parseBusPosXml(is, target, stopCount);
            } finally {
                conn.disconnect();
            }
        } catch (Exception e) {
            target.errorMsg = "위치 API 오류: " + e.getClass().getSimpleName();
        }
    }

    private static void parseBusPosXml(InputStream is, BusModels.RouteArrival target, int stopCount) throws Exception {
        XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
        parser.setInput(is, "UTF-8");

        List<Float> positions = new ArrayList<>();
        String tag = null;
        String lastStnId = null;
        float sectDist = 0f;
        float fullSectDist = 1f;

        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                tag = parser.getName();
                if ("itemList".equals(tag)) {
                    lastStnId = null;
                    sectDist = 0f;
                    fullSectDist = 1f;
                }
            } else if (event == XmlPullParser.TEXT && tag != null) {
                String text = parser.getText().trim();
                if ("lastStnId".equals(tag)) lastStnId = text;
                else if ("sectDist".equals(tag)) sectDist = parseFloatSafe(text, 0f);
                else if ("fullSectDist".equals(tag)) fullSectDist = Math.max(0.001f, parseFloatSafe(text, 1f));
            } else if (event == XmlPullParser.END_TAG) {
                if ("itemList".equals(parser.getName()) && lastStnId != null) {
                    Integer idxObj = stIdToIndex.get(lastStnId);
                    if (idxObj != null && stopCount > 1) {
                        int idx = idxObj;
                        float ratio = Math.max(0f, Math.min(0.98f, sectDist / fullSectDist));
                        // Drop buses that have already passed the last stop
                        if (idx < stopCount - 1) {
                            positions.add(idx + ratio);
                        }
                    }
                }
                tag = null;
            }
            event = parser.next();
        }
        target.busVelocities.clear();
        for (int i = 0; i < positions.size(); i++) {
            float cur = positions.get(i);
            float vel = 0.012f; // default fallback (~1 stop per 83s)
            // Match closest previous position to compute average speed over the 10s poll interval
            float bestDiff = Float.MAX_VALUE;
            for (Float prev : target.prevPollPositions) {
                float diff = cur - prev;
                if (diff >= 0f && diff < 0.8f && diff < bestDiff) {
                    bestDiff = diff;
                    vel = Math.max(0.002f, Math.min(0.06f, diff / 10.0f));
                }
            }
            target.busVelocities.add(vel);
        }
        target.prevPollPositions.clear();
        target.prevPollPositions.addAll(positions);
        target.busPositions.clear();
        target.busPositions.addAll(positions);
    }

    private static float parseFloatSafe(String s, float fallback) {
        try {
            return Float.parseFloat(s);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static void fetchRouteArrival(String busRouteId, BusModels.RouteArrival target,
                                          List<BusModels.StopNode> stopsToPopulate,
                                          List<BusModels.StopNode> rawStopsOut) {
        try {
            String urlStr = "http://ws.bus.go.kr/api/rest/arrive/getArrInfoByRouteAll?serviceKey="
                    + SERVICE_KEY + "&busRouteId=" + busRouteId;
            HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);
            int code = conn.getResponseCode();
            if (code != 200) {
                target.errorMsg = "도착 API HTTP " + code;
                conn.disconnect();
                return;
            }
            try (InputStream is = conn.getInputStream()) {
                parseRouteXml(is, target, stopsToPopulate, rawStopsOut);
                target.errorMsg = "";
            } finally {
                conn.disconnect();
            }
        } catch (Exception e) {
            target.errorMsg = "도착 API 오류: " + e.getClass().getSimpleName();
        }
    }

    private static void parseRouteXml(InputStream is, BusModels.RouteArrival target,
                                      List<BusModels.StopNode> stopsToPopulate,
                                      List<BusModels.StopNode> rawStopsOut) throws Exception {
        XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
        parser.setInput(is, "UTF-8");

        List<BusModels.StopNode> allStops = (stopsToPopulate != null || rawStopsOut != null) ? new ArrayList<>() : null;
        int targetIdx = -1;

        String tag = null;
        String arsId = null;
        String stId = null;
        String stNm = null;
        int traTime1 = -1;
        int traTime2 = -1;
        String arrmsg1 = "";
        String plainNo1 = "";
        int busType1 = 0;
        int reride1 = 0;
        int reride2 = 0;

        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                tag = parser.getName();
                if ("itemList".equals(tag)) {
                    arsId = null;
                    stId = null;
                    stNm = null;
                    traTime1 = -1;
                    traTime2 = -1;
                    arrmsg1 = "";
                    plainNo1 = "";
                    busType1 = 0;
                    reride1 = 0;
                    reride2 = 0;
                }
            } else if (event == XmlPullParser.TEXT && tag != null) {
                String text = parser.getText();
                if ("arsId".equals(tag)) arsId = text.trim();
                else if ("stId".equals(tag)) stId = text.trim();
                else if ("stNm".equals(tag)) stNm = text.trim();
                else if ("traTime1".equals(tag)) traTime1 = parseIntSafe(text, -1);
                else if ("traTime2".equals(tag)) traTime2 = parseIntSafe(text, -1);
                else if ("arrmsg1".equals(tag)) arrmsg1 = text;
                else if ("plainNo1".equals(tag)) plainNo1 = text.trim();
                else if ("busType1".equals(tag)) busType1 = parseIntSafe(text, 0);
                else if ("reride_Num1".equals(tag)) reride1 = parseIntSafe(text, 0);
                else if ("reride_Num2".equals(tag)) reride2 = parseIntSafe(text, 0);
            } else if (event == XmlPullParser.END_TAG) {
                if ("itemList".equals(parser.getName())) {
                    if (allStops != null && arsId != null && stId != null && stNm != null) {
                        boolean isTarget = TARGET_ARS_ID.equals(arsId);
                        if (isTarget) targetIdx = allStops.size();
                        allStops.add(new BusModels.StopNode(arsId, stId, stNm, isTarget));
                    }
                    if (TARGET_ARS_ID.equals(arsId)) {
                        target.etaSeconds = traTime1;
                        target.secondEtaSeconds = traTime2;
                        target.stopsAway = extractStopsAway(arrmsg1);
                        target.congestion = mapCongestion(reride1);
                        target.secondCongestion = mapCongestion(reride2);
                        target.plateNo1 = plainNo1;
                        target.isLowFloor = (busType1 == 1);
                        if (allStops == null) return;
                    }
                }
                tag = null;
            }
            event = parser.next();
        }

        if (rawStopsOut != null && allStops != null) {
            rawStopsOut.clear();
            rawStopsOut.addAll(allStops);
        }
        if (stopsToPopulate != null && allStops != null && targetIdx >= 0) {
            int from = Math.max(0, targetIdx - CORRIDOR_RADIUS);
            int to = Math.min(allStops.size() - 1, targetIdx + CORRIDOR_RADIUS);
            stopsToPopulate.clear();
            stIdToIndex.clear();
            for (int i = from; i <= to; i++) {
                BusModels.StopNode node = allStops.get(i);
                stIdToIndex.put(node.stId, stopsToPopulate.size());
                stopsToPopulate.add(node);
            }
        }
    }

    private static String mapCongestion(int code) {
        if (code == 3) return "여유";
        if (code == 4) return "보통";
        if (code >= 5) return "혼잡";
        return "";
    }

    private static int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    private static int extractStopsAway(String msg) {
        if (msg == null) return 0;
        if (msg.contains("곧 도착")) return 0;
        int idx = msg.indexOf("번째 전");
        if (idx > 0) {
            int start = idx - 1;
            while (start >= 0 && Character.isDigit(msg.charAt(start))) start--;
            int val = parseIntSafe(msg.substring(start + 1, idx), 0);
            return val + 1;
        }
        return -1;
    }
}
