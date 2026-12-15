package com.bslx.XueXiMod.gui;

import java.util.*;

/** Native-size tiles on authored constellation lanes. Only LearningGraph supplies prerequisites. */
public final class ImprintTreeGeometry {
    public static final double MINIMUM_ZOOM = 0.75, MAXIMUM_ZOOM = 2.0;
    private static final int GRID = 4;
    // Permanent growth corridors. Martial/water/rule branches cannot occupy wood/earth/metal space.
    public static final double[] SECTOR_START = {215, 265, 345, 75, 45, 165, 115};
    public static final double[] SECTOR_END = {265, 345, 405, 115, 75, 215, 165};
    public static final int[][] ANCHORS = {
            {-42, -66}, {42, -66}, {64, -20}, {-24, 68}, {24, 66}, {-64, -26}, {-56, 36}
    };
    private ImprintTreeGeometry() { }
    public static final class Spec {
        public final String techniqueId;
        public final int group, nameWidth, lineHeight;
        public final List<List<String>> parents;
        public Spec(String techniqueId, int group, int nameWidth, int lineHeight, List<List<String>> parents) {
            this.techniqueId = techniqueId; this.group = Math.floorMod(group, 7);
            this.nameWidth = Math.max(1, nameWidth); this.lineHeight = Math.max(1, lineHeight);
            this.parents = parents == null ? List.of() : parents;
        }
    }
    public static final class Route {
        public final int parent, child, group;
        public final double[] coordinateX, coordinateY;
        public final boolean trunk;
        Route(int parent, int child, int group, boolean trunk, List<Point> points) {
            this.parent = parent; this.child = child; this.group = group; this.trunk = trunk;
            coordinateX = new double[points.size()]; coordinateY = new double[points.size()];
            for (int pointIndex = 0; pointIndex < points.size(); pointIndex++) { coordinateX[pointIndex] = points.get(pointIndex).coordinateX; coordinateY[pointIndex] = points.get(pointIndex).coordinateY; }
        }
    }
    public static final class Layout {
        public final double[] coordinateX, coordinateY;
        public final List<Route> routes;
        public final int rawEdges, uniqueEdges;
        public final int[] depth;
        public final Set<String> hiddenEdges;
        Layout(double[] coordinateX, double[] coordinateY, List<Route> routes, int raw, int unique, int[] depth) {
            this(coordinateX, coordinateY, routes, raw, unique, depth, Set.of());
        }
        Layout(double[] coordinateX, double[] coordinateY, List<Route> routes, int raw, int unique, int[] depth, Set<String> hiddenEdges) {
            this.coordinateX = coordinateX; this.coordinateY = coordinateY; this.routes = List.copyOf(routes);
            rawEdges = raw; uniqueEdges = unique; this.depth = depth;
            this.hiddenEdges = hiddenEdges == null ? Set.of() : Set.copyOf(hiddenEdges);
        }
    }
    private record Point(double coordinateX, double coordinateY) { }
    private record Edge(int from, int destination) { }

    public static Layout layout(List<Spec> specs) {
        int nodeCount = specs.size(), raw = 0;
        Map<String, Integer> ids = new HashMap<>();
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) ids.put(specs.get(nodeIndex).techniqueId, nodeIndex);
        List<Edge> edges = new ArrayList<>();
        for (int child = 0; child < nodeCount; child++) for (List<String> alternatives : specs.get(child).parents)
            for (String techniqueId : alternatives) {
                Integer parent = ids.get(techniqueId);
                if (parent == null || parent == child) continue;
                raw++;
                Edge edge = new Edge(parent, child);
                if (!edges.contains(edge)) edges.add(edge);
            }
        int[] depth = new int[nodeCount];
        for (int pass = 0; pass < nodeCount; pass++) {
            boolean changed = false;
            for (Edge edge : edges) if (depth[edge.destination] <= depth[edge.from]) { depth[edge.destination] = depth[edge.from] + 1; changed = true; }
            if (!changed) break;
            if (pass == nodeCount - 1) throw new IllegalArgumentException("Cyclic imprint learning graph");
        }
        Map<String, Point> guides = guides();
        // Linear progressions own straight radial lanes, independent of the other root clusters.
        ray(specs,ids,edges,guides,"rule_dual_release",208,80,155);
        chain(specs,ids,edges,guides,"sword_flying_edge",-520,-176,-80,-48);
        chain(specs,ids,edges,guides,"rule_double_cast",-240,280,-72,72);
        double[] coordinateX = new double[nodeCount], coordinateY = new double[nodeCount]; boolean[] placed = new boolean[nodeCount];
        List<Integer> order = new ArrayList<>();
        for (int nodeIndex = 0; nodeIndex < nodeCount; nodeIndex++) order.add(nodeIndex);
        order.sort(Comparator.comparingInt((Integer nodeIndex) -> depth[nodeIndex]).thenComparing(nodeIndex -> specs.get(nodeIndex).techniqueId));
        for (int nodeIndex : order) {
            Point guide = guides.get(specs.get(nodeIndex).techniqueId);
            if (guide == null) guide = fallback(specs, edges, nodeIndex, coordinateX, coordinateY, placed, depth[nodeIndex]);
            double requiredRadius = 0;
            for (Edge edge : edges) if (edge.destination == nodeIndex)
                requiredRadius = Math.max(requiredRadius, Math.hypot(coordinateX[edge.from], coordinateY[edge.from]) + 1);
            double radius = Math.hypot(guide.coordinateX, guide.coordinateY);
            if (radius < requiredRadius) guide = new Point(snap(guide.coordinateX * requiredRadius / radius), snap(guide.coordinateY * requiredRadius / radius));
            Point point = guide;
            for (int attempt = 0; attempt < 200 && occupied(specs, nodeIndex, point, coordinateX, coordinateY, placed); attempt++) {
                double radians = Math.atan2(guide.coordinateY, guide.coordinateX), radial = 8 * (attempt / 5 + 1), side = (attempt % 5 - 2) * 8;
                point = new Point(snap(guide.coordinateX + Math.cos(radians) * radial - Math.sin(radians) * side),
                        snap(guide.coordinateY + Math.sin(radians) * radial + Math.cos(radians) * side));
            }
            if (occupied(specs, nodeIndex, point, coordinateX, coordinateY, placed)) {
                double angle = Math.toRadians((SECTOR_START[specs.get(nodeIndex).group] + SECTOR_END[specs.get(nodeIndex).group]) / 2);
                double fallbackRadius = Math.max(requiredRadius, Math.hypot(point.coordinateX, point.coordinateY));
                do {
                    fallbackRadius += 80;
                    point = new Point(snap(Math.cos(angle) * fallbackRadius), snap(Math.sin(angle) * fallbackRadius));
                } while (occupied(specs, nodeIndex, point, coordinateX, coordinateY, placed));
            }
            coordinateX[nodeIndex] = point.coordinateX; coordinateY[nodeIndex] = point.coordinateY; placed[nodeIndex] = true;
        }
        Router router = new Router(specs, coordinateX, coordinateY);
        edges.sort(Comparator.comparingDouble(edge -> Math.hypot(coordinateX[edge.from] - coordinateX[edge.destination], coordinateY[edge.from] - coordinateY[edge.destination])));
        for (Edge edge : edges) router.connect(edge.from, edge.destination, false);
        router.roots(edges);
        return new Layout(coordinateX, coordinateY, router.routes, raw, edges.size(), depth, router.hidden);
    }
    private static void chain(List<Spec> specs, Map<String, Integer> ids, List<Edge> edges,
                              Map<String, Point> guides, String root, double coordinateX, double coordinateY, double deltaX, double deltaY) {
        Integer node = ids.get(root); Set<Integer> seen = new HashSet<>();
        while (node != null && seen.add(node)) {
            guides.put(specs.get(node).techniqueId, new Point(coordinateX, coordinateY));
            int parent = node;
            List<Edge> children = edges.stream().filter(edge -> edge.from == parent).toList();
            node = children.size() == 1 ? children.get(0).destination : null;
            coordinateX += deltaX; coordinateY += deltaY;
        }
    }
    private static void ray(List<Spec> specs, Map<String,Integer> ids, List<Edge> edges,
                            Map<String,Point> guides,String root,double radius,double step,double degrees) {
        Integer node=ids.get(root);Set<Integer> seen=new HashSet<>();double radians=Math.toRadians(degrees);
        while(node!=null && seen.add(node)) {
            guides.put(specs.get(node).techniqueId,new Point(snap(Math.cos(radians)*radius),snap(Math.sin(radians)*radius)));
            int parent=node;List<Edge> children=edges.stream().filter(edge->edge.from==parent).toList();
            node=children.size()==1?children.get(0).destination:null;radius+=step;
        }
    }
    private static boolean inSector(int group, Point point) {
        double radians=Math.toDegrees(Math.atan2(point.coordinateY,point.coordinateX));
        while(radians<SECTOR_START[group]) radians+=360;
        return radians<=SECTOR_END[group]+.0001;
    }
    /** Family guides are UI composition only, never gameplay or inferred prerequisites. */
    private static Map<String, Point> guides() {
        Map<String, Point> guideMap = new HashMap<>();
        put(guideMap, -104, -192, "vine_mark");
        put(guideMap, -152, -272, "parasite_seed");
        put(guideMap, -200, -248, "rose_thorn_whip");
        put(guideMap, -248, -320, "rose_thorn_draw");
        put(guideMap, -296, -392, "peach_zhuozhuo");
        put(guideMap, -480, -440, "peach_snap_blossom");
        put(guideMap, -392, -528, "peach_startled_petals");
        put(guideMap, -344, -456, "peach_flying_petals");
        put(guideMap, -392, -392, "peach_gathered_petals");
        put(guideMap, -344, -328, "peach_crimson_wave");
        put(guideMap, -392, -264, "peach_returning_wind");
        put(guideMap, -296, -456, "peach_wuling_spring");
        put(guideMap, -248, -456, "suisui_kurong");
        put(guideMap, -200, -32, "phantom_sword");
        put(guideMap, -280, -32, "sword_array");
        put(guideMap, -360, -32, "phantom_sword_surge");
        put(guideMap, -440, -32, "sword_return_all");
        put(guideMap, -280, -104, "sword_come");
        put(guideMap, -280, 32, "sword_flight");
        put(guideMap, -360, -104, "space_cut");
        put(guideMap, -360, -176, "sword_thrust");
        put(guideMap, -440, -176, "sword_horizontal_slash");
        put(guideMap, -440, -248, "sword_vertical_slash");
        put(guideMap, -520, -216, "sword_oblique_slash");
        put(guideMap, -520, -288, "sword_guard");
        put(guideMap, -360, 40, "movement_dash");
        put(guideMap, -440, 40, "movement_leap");
        put(guideMap, -520, 72, "movement_spin");
        put(guideMap, -520, 0, "clone_body");
        put(guideMap, -520, -72, "rule_cooperative");
        put(guideMap, -440, -104, "magic_arcane_missile");
        put(guideMap, -520, -144, "magic_create_water");
        put(guideMap, 96, -176, "fire_seed_sow");
        put(guideMap, 176, -176, "fire_kindle");
        put(guideMap, 296, -280, "fire_heat_up");
        put(guideMap, 296, -360, "fire_cool");
        put(guideMap, 72, -280, "fire_pick_lamp");
        put(guideMap, 136, -280, "fire_detonate");
        put(guideMap, 248, -216, "fire_scorch_field");
        put(guideMap, 72, -360, "fire_liaoli");
        put(guideMap, 200, -360, "fire_burn");
        put(guideMap, 376, -280, "fire_liaoyuan");
        put(guideMap, 336, -440, "fire_fentian");
        put(guideMap, 160, -96, "fire_spark");
        put(guideMap, 240, -128, "fire_orb");
        put(guideMap, 320, -160, "fire_burst");
        put(guideMap, 400, -192, "heat_beam");
        put(guideMap, 456, -264, "fire_meteorite");
        put(guideMap, 456, -336, "fire_shock_ring");
        put(guideMap, 16, -176, "magic_ignite");
        put(guideMap, 16, -248, "fire_flame_trail");
        put(guideMap, 16, -320, "fire_upwell");
        put(guideMap, 16, -392, "fire_nether_gloom");
        put(guideMap, 176, 16, "tide_mark");
        put(guideMap, 192, 88, "water_wave");
        put(guideMap, 272, 16, "water_prison");
        put(guideMap, 288, 88, "water_disperse");
        put(guideMap, 264, 160, "water_vortex");
        put(guideMap, 320, 232, "water_bubble_column");
        put(guideMap, 448, 144, "water_mist");
        put(guideMap, 448, 240, "water_deep_pressure");
        put(guideMap, 320, -40, "water_weeping_arc");
        put(guideMap, 400, -64, "water_phantom");
        put(guideMap, 400, 16, "water_blade");
        put(guideMap, 400, 96, "tide_sever");
        put(guideMap, 480, 16, "water_curtain");
        put(guideMap, 480, 96, "water_ring");
        put(guideMap, 568, 56, "water_yielding_ribbon");
        put(guideMap, -24, 192, "stone_hammer");
        put(guideMap, -56, 272, "sinking_edge");
        put(guideMap, 32, 288, "earth_break_ground");
        put(guideMap, 112, 208, "keen_mark");
        put(guideMap, 160, 288, "metal_needle");
        put(guideMap, -264, 432, "rule_cast_anchor");
        put(guideMap, -296, 512, "rule_surface_anchor");
        put(guideMap, -376, 560, "trajectory_3d_interleave");
        put(guideMap, -216, 360, "universal_lock_target");
        put(guideMap, -456, 328, "trajectory_parallel");
        put(guideMap, -536, 328, "trajectory_drop");
        put(guideMap, -456, 408, "trajectory_tracking");
        put(guideMap, -536, 408, "trajectory_storm");
        put(guideMap, -160, 176, "rule_gather_energy");
        put(guideMap, -240, 192, "rule_stagger");
        put(guideMap, -320, 224, "test_sustained");
        put(guideMap, -384, 288, "rule_hit_continue");
        put(guideMap, -320, 288, "rule_domain_bind");
        return guideMap;
    }
    private static void put(Map<String, Point> guideMap, double coordinateX, double coordinateY, String techniqueId) { guideMap.put(techniqueId, new Point(coordinateX, coordinateY)); }
    private static double snap(double value) { return Math.rint(value / GRID) * GRID; }
    private static Point fallback(List<Spec> specs, List<Edge> edges, int nodeIndex, double[] coordinateX, double[] coordinateY, boolean[] placed, int depth) {
        double parentSumX = 0, parentSumY = 0; int parents = 0;
        for (Edge edge : edges) if (edge.destination == nodeIndex && placed[edge.from]) { parentSumX += coordinateX[edge.from]; parentSumY += coordinateY[edge.from]; parents++; }
        double[] angles = {-120, -55, 15, 95, 60, 190, 140};
        int group = specs.get(nodeIndex).group;
        double degrees = parents > 0 ? Math.toDegrees(Math.atan2(parentSumY, parentSumX)) : angles[group];
        while (degrees < SECTOR_START[group]) degrees += 360;
        if (degrees > SECTOR_END[group]) degrees = (SECTOR_START[group] + SECTOR_END[group]) / 2;
        degrees = Math.max(SECTOR_START[group] + 8, Math.min(SECTOR_END[group] - 8, degrees));
        double radians = Math.toRadians(degrees);
        double radius = parents > 0 ? Math.hypot(parentSumX / parents, parentSumY / parents) + 80 : 192 + depth * 76;
        return new Point(snap(Math.cos(radians) * radius), snap(Math.sin(radians) * radius));
    }
    public static double halfWidth(Spec nodeSpec) { return Math.max(17, nodeSpec.nameWidth / 2.0 + 4); }
    public static double top(Spec nodeSpec) { return 18; }
    public static double bottom(Spec nodeSpec) { return 16 + nodeSpec.lineHeight; }
    public static boolean separated(Spec firstSpec, double firstX, double firstY, Spec secondSpec, double secondX, double secondY, double zoom) {
        return Math.abs(firstX - secondX) * zoom >= halfWidth(firstSpec) + halfWidth(secondSpec) + 4
                || (secondY - firstY) * zoom >= bottom(firstSpec) + top(secondSpec) + 4 || (firstY - secondY) * zoom >= bottom(secondSpec) + top(firstSpec) + 4;
    }
    private static boolean occupied(List<Spec> specs, int nodeIndex, Point point, double[] coordinateX, double[] coordinateY, boolean[] placed) {
        Spec spec = specs.get(nodeIndex);
        if (altarHit(spec, point.coordinateX, point.coordinateY, MINIMUM_ZOOM)) return true;
        double halfSpan=halfWidth(spec)/MINIMUM_ZOOM;
        for(double deltaX:new double[]{-halfSpan,halfSpan}) for(double deltaY:new double[]{-top(spec)/MINIMUM_ZOOM,bottom(spec)/MINIMUM_ZOOM})
            if(!inSector(spec.group,new Point(point.coordinateX+deltaX,point.coordinateY+deltaY))) return true;
        for (int otherIndex = 0; otherIndex < specs.size(); otherIndex++) if (placed[otherIndex] && !separated(specs.get(nodeIndex), point.coordinateX, point.coordinateY, specs.get(otherIndex), coordinateX[otherIndex], coordinateY[otherIndex], MINIMUM_ZOOM)) return true;
        return false;
    }
    private static boolean altarHit(Spec nodeSpec, double coordinateX, double coordinateY, double zoom) {
        return coordinateX * zoom + halfWidth(nodeSpec) > -98 && coordinateX * zoom - halfWidth(nodeSpec) < 98
                && coordinateY * zoom + bottom(nodeSpec) > -100 && coordinateY * zoom - top(nodeSpec) < 100;
    }

    private static final class Router {
        final List<Spec> specs; final double[] coordinateX, coordinateY;
        final List<Route> routes = new ArrayList<>();
        final Set<String> hidden = new TreeSet<>();
        Router(List<Spec> specs, double[] coordinateX, double[] coordinateY) { this.specs = specs; this.coordinateX = coordinateX; this.coordinateY = coordinateY; }
        Point activeJoint, activeStart;
        int activeGroup;
        int activeLane = -1;
        boolean decorative;
        void connect(int parent, int child, boolean trunk) {
            Point firstPoint = new Point(coordinateX[parent], coordinateY[parent]), secondPoint = new Point(coordinateX[child], coordinateY[child]);
            decorative = trunk; activeStart = firstPoint; activeGroup = specs.get(child).group;
            activeLane = lane(parent, child);
            List<Point> points = null;
            Point joint = sameSector(parent, child) ? alternativeJoint(parent, child) : null;
            if (joint != null) {
                activeJoint = joint;
                List<Point> head = route(firstPoint, joint, parent, child);
                List<Point> tail = head == null ? null : route(joint, secondPoint, parent, child);
                if (head != null && tail != null) {
                    points = new ArrayList<>(head);
                    points.addAll(tail.subList(1, tail.size()));
                }
            }
            activeJoint = null;
            if (points == null) points = route(firstPoint, secondPoint, parent, child);
            if (points == null) hidden.add(specs.get(parent).techniqueId + "\u0000" + specs.get(child).techniqueId);
            else routes.add(new Route(parent, child, specs.get(child).group, trunk, points));
        }
        List<Point> route(Point firstPoint, Point secondPoint, int parent, int child) {
            try { return path(firstPoint, secondPoint, parent, child); }
            catch (IllegalStateException blocked) { return null; }
        }
        Set<String> parentSet(int child) {
            Set<String> result = new TreeSet<>();
            for (List<String> group : specs.get(child).parents) result.addAll(group);
            return result;
        }
        boolean sameSector(int parent, int child) {
            return specs.get(parent).group == specs.get(child).group;
        }
        int lane(int parent, int child) {
            if (parent < 0 || sameSector(parent, child)) return specs.get(child).group;
            int parentGroup = specs.get(parent).group, childGroup = specs.get(child).group;
            int span = Math.floorMod(childGroup - parentGroup, 7);
            return span == 1 || span == 6 ? parentGroup * 7 + childGroup : -1;
        }
        Point alternativeJoint(int parent, int child) {
            Set<String> chosen = parentSet(child);
            if (chosen.size() < 2 || specs.get(child).group == 5) return null;
            double totalX=0,totalY=0,rightmost=-10000,uppermost=10000,lowermost=-10000;int count=0;
            for (int nodeIndex=0;nodeIndex<specs.size();nodeIndex++) if (chosen.contains(specs.get(nodeIndex).techniqueId)) {
                totalX+=coordinateX[nodeIndex];totalY+=coordinateY[nodeIndex];count++;rightmost=Math.max(rightmost,coordinateX[nodeIndex]);uppermost=Math.min(uppermost,coordinateY[nodeIndex]);lowermost=Math.max(lowermost,coordinateY[nodeIndex]);
            }
            int childGroup=specs.get(child).group;
            if (chosen.size()>2) return new Point(snap(totalX/count),snap(totalY/count));
            if (childGroup==1 && Math.abs(lowermost-uppermost)<1 || childGroup==6)
                return new Point(snap(totalX/count),snap(totalY/count+(childGroup==1?-40:40)));
            return new Point(snap(rightmost+40),snap(totalY/count));
        }
        List<Point> path(Point firstPoint, Point secondPoint, int parent, int child) {
            List<List<Point>> candidates = new ArrayList<>();
            candidates.add(List.of(firstPoint, secondPoint)); candidates.add(List.of(firstPoint, new Point(firstPoint.coordinateX, secondPoint.coordinateY), secondPoint)); candidates.add(List.of(firstPoint, new Point(secondPoint.coordinateX, firstPoint.coordinateY), secondPoint));
            double middleX = snap((firstPoint.coordinateX + secondPoint.coordinateX) / 2), middleY = snap((firstPoint.coordinateY + secondPoint.coordinateY) / 2);
            for (int offset = 0; offset <= 144; offset += 16) for (int sign : new int[]{-1, 1}) {
                candidates.add(List.of(firstPoint, new Point(middleX + sign * offset, firstPoint.coordinateY), new Point(middleX + sign * offset, secondPoint.coordinateY), secondPoint));
                candidates.add(List.of(firstPoint, new Point(firstPoint.coordinateX, middleY + sign * offset), new Point(secondPoint.coordinateX, middleY + sign * offset), secondPoint));
            }
            candidates.sort(Comparator.comparingDouble(ImprintTreeGeometry::length));
            for (List<Point> candidate : candidates) if (clear(candidate, parent, child)) return simplify(candidate);
            if (activeLane >= 7) {
                List<Point> around = crossOuter(firstPoint, secondPoint, parent, child);
                if (around != null) return around;
            }
            try { return search(firstPoint, secondPoint, parent, child); }
            catch (IllegalStateException blocked) {
                List<Point> outer = outerPath(firstPoint, secondPoint, parent, child);
                if (outer != null) return outer;
                throw blocked;
            }
        }

        List<Point> crossOuter(Point firstPoint, Point secondPoint, int parent, int child) {
            int parentSector = activeLane / 7, childSector = activeLane % 7;
            Double shared = sharedBoundary(parentSector, childSector);
            if (shared == null) return null;
            double boundary = Math.toRadians(shared);
            double base = Math.max(Math.hypot(firstPoint.coordinateX, firstPoint.coordinateY), Math.hypot(secondPoint.coordinateX, secondPoint.coordinateY));
            for (int nodeIndex = 0; nodeIndex < specs.size(); nodeIndex++) {
                if (specs.get(nodeIndex).group == parentSector || specs.get(nodeIndex).group == childSector)
                    base = Math.max(base, Math.hypot(coordinateX[nodeIndex], coordinateY[nodeIndex]));
            }
            for (int extra = 64; extra <= 512; extra += 64) for (int shift : new int[]{8, 18, 30}) {
                List<Point> points = new ArrayList<>();
                points.add(firstPoint);
                leaveSector(points, firstPoint, parentSector, boundary, base + extra, shift);
                enterSector(points, secondPoint, childSector, boundary, base + extra, shift);
                points.add(secondPoint);
                if (clear(points, parent, child)) return simplify(points);
            }
            return null;
        }
        Double sharedBoundary(int first, int second) {
            for (double start : new double[]{SECTOR_START[first], SECTOR_END[first]})
                for (double end : new double[]{SECTOR_START[second], SECTOR_END[second]}) {
                    double delta = Math.abs(start - end);
                    if (delta < .1 || Math.abs(delta - 360) < .1) return start;
                }
            return null;
        }
        double sectorAngle(Point point, int sector) {
            double degrees = Math.toDegrees(Math.atan2(point.coordinateY, point.coordinateX));
            while (degrees < SECTOR_START[sector]) degrees += 360;
            while (degrees - SECTOR_START[sector] >= 360) degrees -= 360;
            return Math.toRadians(Math.max(SECTOR_START[sector] + .4, Math.min(SECTOR_END[sector] - .4, degrees)));
        }
        double boundaryAngle(double boundary, int sector) {
            double degrees = Math.toDegrees(boundary);
            while (degrees < SECTOR_START[sector]) degrees += 360;
            return Math.toRadians(Math.max(SECTOR_START[sector] + .4, Math.min(SECTOR_END[sector] - .4, degrees)));
        }
        Point polar(double radians, double radius) {
            return new Point(snap(Math.cos(radians) * radius), snap(Math.sin(radians) * radius));
        }
        void addArc(List<Point> points, double from, double endAngle, double radius) {
            int steps = Math.max(1, (int) Math.ceil(Math.abs(endAngle - from) * radius / 36));
            for (int step = 1; step <= steps; step++) {
                double angle = from + (endAngle - from) * step / steps;
                points.add(polar(angle, radius));
            }
        }
        void leaveSector(List<Point> points, Point origin, int sector, double boundary, double radius, int shiftDegrees) {
            double originAngle = sectorAngle(origin, sector), edge = boundaryAngle(boundary, sector);
            double delta = edge - originAngle;
            double shift = Math.abs(delta) <= Math.toRadians(shiftDegrees) ? delta / 2 : Math.copySign(Math.toRadians(shiftDegrees), delta);
            double side = originAngle + shift, current = Math.hypot(origin.coordinateX, origin.coordinateY);
            points.add(polar(side, current));
            points.add(polar(side, radius));
            addArc(points, side, edge, radius);
        }
        void enterSector(List<Point> points, Point target, int sector, double boundary, double radius, int shiftDegrees) {
            double targetAngle = sectorAngle(target, sector), edge = boundaryAngle(boundary, sector);
            double delta = targetAngle - edge;
            double shift = Math.abs(delta) <= Math.toRadians(shiftDegrees) ? delta / 2 : Math.copySign(Math.toRadians(shiftDegrees), delta);
            double side = edge + shift;
            addArc(points, edge, side, radius);
            points.add(polar(side, Math.hypot(target.coordinateX, target.coordinateY)));
        }

        List<Point> outerPath(Point firstPoint, Point secondPoint, int parent, int child) {
            if (activeLane < 0 || activeLane >= 7) return null;
            double[] radii = {Math.hypot(firstPoint.coordinateX, firstPoint.coordinateY), Math.hypot(secondPoint.coordinateX, secondPoint.coordinateY)};
            double start = Math.toRadians(SECTOR_START[activeLane] + 3), end = Math.toRadians(SECTOR_END[activeLane] - 3);
            for (int extra = 160; extra <= 960; extra += 80) {
                double radius = Math.max(radii[0], radii[1]) + extra;
                List<Point> points = new ArrayList<>();
                points.add(firstPoint);
                points.add(new Point(snap(Math.cos(Math.atan2(firstPoint.coordinateY, firstPoint.coordinateX)) * radius), snap(Math.sin(Math.atan2(firstPoint.coordinateY, firstPoint.coordinateX)) * radius)));
                double from = Math.atan2(firstPoint.coordinateY, firstPoint.coordinateX), endAngle = Math.atan2(secondPoint.coordinateY, secondPoint.coordinateX);
                while (from < start) from += Math.PI * 2; while (endAngle < start) endAngle += Math.PI * 2;
                from = Math.max(start, Math.min(end, from)); endAngle = Math.max(start, Math.min(end, endAngle));
                int steps = Math.max(1, (int) Math.ceil(Math.abs(endAngle - from) * radius / 48));
                for (int step = 0; step <= steps; step++) {
                    double angle = from + (endAngle - from) * step / steps;
                    points.add(new Point(snap(Math.cos(angle) * radius), snap(Math.sin(angle) * radius)));
                }
                points.add(new Point(snap(Math.cos(Math.atan2(secondPoint.coordinateY, secondPoint.coordinateX)) * radius), snap(Math.sin(Math.atan2(secondPoint.coordinateY, secondPoint.coordinateX)) * radius)));
                points.add(secondPoint);
                if (clear(points, parent, child)) return simplify(points);
            }
            return null;
        }

        boolean clear(List<Point> path, int parent, int child) {
            for (int pointIndex = 1; pointIndex < path.size(); pointIndex++) if (blocked(path.get(pointIndex - 1), path.get(pointIndex), parent, child)) return false;
            return true;
        }
        boolean blocked(Point firstPoint, Point secondPoint, int parent, int child) {
            if (!insideLane(firstPoint) || !insideLane(secondPoint)) return true;
            if (clip(firstPoint.coordinateX, firstPoint.coordinateY, secondPoint.coordinateX, secondPoint.coordinateY, -98 / MINIMUM_ZOOM, -100 / MINIMUM_ZOOM, 98 / MINIMUM_ZOOM, 100 / MINIMUM_ZOOM) != null) return true;
            for (int nodeIndex = 0; nodeIndex < specs.size(); nodeIndex++) {
                if (nodeIndex == parent || nodeIndex == child) continue;
                Spec nodeSpec = specs.get(nodeIndex); double halfSpan = (halfWidth(nodeSpec) + 2) / MINIMUM_ZOOM;
                if (clip(firstPoint.coordinateX, firstPoint.coordinateY, secondPoint.coordinateX, secondPoint.coordinateY, coordinateX[nodeIndex] - halfSpan, coordinateY[nodeIndex] - (top(nodeSpec) + 2) / MINIMUM_ZOOM,
                        coordinateX[nodeIndex] + halfSpan, coordinateY[nodeIndex] + (bottom(nodeSpec) + 2) / MINIMUM_ZOOM) != null) return true;
            }
            for (Route existingRoute : routes) for (int pointIndex = 1; pointIndex < existingRoute.coordinateX.length; pointIndex++) {
                Point thirdPoint = new Point(existingRoute.coordinateX[pointIndex - 1], existingRoute.coordinateY[pointIndex - 1]), fourthPoint = new Point(existingRoute.coordinateX[pointIndex], existingRoute.coordinateY[pointIndex]);
                if (!intersects(firstPoint, secondPoint, thirdPoint, fourthPoint)) continue;
                if (sharesStem(firstPoint, secondPoint, thirdPoint, fourthPoint, parent, child, existingRoute)) continue;
                if (activeJoint != null && atJoint(firstPoint,secondPoint,thirdPoint,fourthPoint,activeJoint)) continue;
                if (activeJoint != null && existingRoute.child == child && pointIndex == existingRoute.coordinateX.length-1
                        && (near(firstPoint,activeJoint)||near(secondPoint,activeJoint)) && onSegment(thirdPoint,fourthPoint,activeJoint)) continue;
                if (decorative && existingRoute.group == activeGroup && activeStart != null && atJoint(firstPoint,secondPoint,thirdPoint,fourthPoint,activeStart)) continue;
                if (activeLane >= 7 && boundaryTouch(firstPoint, secondPoint, thirdPoint, fourthPoint)) continue;
                return true;
            }
            return false;
        }

        boolean boundaryTouch(Point firstPoint, Point secondPoint, Point thirdPoint, Point fourthPoint) {
            Point hit = intersection(firstPoint, secondPoint, thirdPoint, fourthPoint);
            if (hit == null) return false;
            int first = activeLane / 7, second = activeLane % 7;
            return boundary(hit, first) || boundary(hit, second);
        }
        boolean boundary(Point point, int sector) {
            for (double degrees : new double[]{SECTOR_START[sector], SECTOR_END[sector]}) {
                double angle = Math.toRadians(degrees);
                Point ray = new Point(Math.cos(angle), Math.sin(angle));
                if (Math.abs(point.coordinateX * ray.coordinateY - point.coordinateY * ray.coordinateX) > Math.max(4, Math.hypot(point.coordinateX, point.coordinateY) * .02)) continue;
                double along = point.coordinateX * ray.coordinateX + point.coordinateY * ray.coordinateY;
                if (along >= -4) return true;
            }
            return false;
        }
        Point intersection(Point firstPoint, Point secondPoint, Point thirdPoint, Point fourthPoint) {
            double area = cross(firstPoint, secondPoint, thirdPoint) - cross(firstPoint, secondPoint, fourthPoint);
            if (Math.abs(area) < .001) return null;
            double ratio = cross(firstPoint, secondPoint, thirdPoint) / area;
            return new Point(thirdPoint.coordinateX + (fourthPoint.coordinateX - thirdPoint.coordinateX) * ratio, thirdPoint.coordinateY + (fourthPoint.coordinateY - thirdPoint.coordinateY) * ratio);
        }

        boolean insideLane(Point point) {
            if (activeLane >= 0 && activeLane < 7) return inSector(activeLane, point);
            if (activeLane < 0) return false;
            return inSector(activeLane / 7, point) || inSector(activeLane % 7, point);
        }
        boolean atJoint(Point firstPoint, Point secondPoint, Point thirdPoint, Point fourthPoint, Point point) {
            if ((near(firstPoint,point)||near(secondPoint,point)) && (near(thirdPoint,point)||near(fourthPoint,point))) return true;
            return (near(thirdPoint,point)||near(fourthPoint,point)) && Math.abs(cross(firstPoint,secondPoint,thirdPoint))<.001 && Math.abs(cross(firstPoint,secondPoint,fourthPoint))<.001;
        }
        boolean sharesStem(Point firstPoint, Point secondPoint, Point thirdPoint, Point fourthPoint, int parent, int child, Route existingRoute) {
            for (int nodeIndex : new int[]{parent, child}) {
                if (nodeIndex < 0 || existingRoute.parent != nodeIndex && existingRoute.child != nodeIndex) continue;
                Point point = new Point(coordinateX[nodeIndex], coordinateY[nodeIndex]);
                if ((near(firstPoint, point) || near(secondPoint, point)) && (near(thirdPoint, point) || near(fourthPoint, point))) return true;
                if (Math.abs(cross(firstPoint, secondPoint, thirdPoint)) < .001 && Math.abs(cross(firstPoint, secondPoint, fourthPoint)) < .001
                        && Math.min(distance(firstPoint, point), distance(secondPoint, point)) < 48) return true;
            }
            return false;
        }
        List<Point> search(Point firstPoint, Point secondPoint, int parent, int child) {
            int margin = 128;
            int left = (int) snap(Math.min(firstPoint.coordinateX, secondPoint.coordinateX) - margin), top = (int) snap(Math.min(firstPoint.coordinateY, secondPoint.coordinateY) - margin);
            int columnCount = (int) (Math.abs(firstPoint.coordinateX - secondPoint.coordinateX) + margin * 2) / GRID + 1, rowCount = (int) (Math.abs(firstPoint.coordinateY - secondPoint.coordinateY) + margin * 2) / GRID + 1;
            int start = ((int) (firstPoint.coordinateY - top) / GRID * columnCount + (int) (firstPoint.coordinateX - left) / GRID) * 4;
            int target = (int) (secondPoint.coordinateY - top) / GRID * columnCount + (int) (secondPoint.coordinateX - left) / GRID;
            double[] cost = new double[columnCount * rowCount * 4]; Arrays.fill(cost, Double.POSITIVE_INFINITY);
            int[] previous = new int[cost.length]; Arrays.fill(previous, -1);
            record Visit(int key, double cost, double score) { }
            PriorityQueue<Visit> queue = new PriorityQueue<>(Comparator.comparingDouble(Visit::score));
            for (int direction = 0; direction < 4; direction++) { cost[start + direction] = 0; queue.add(new Visit(start + direction, 0, 0)); }
            int[] deltaX = {1, 0, -1, 0}, deltaY = {0, 1, 0, -1}; int end = -1;
            while (!queue.isEmpty()) {
                Visit visit = queue.remove(); int key = visit.key;
                if (visit.cost != cost[key]) continue;
                int cell = key / 4, cellX = cell % columnCount, cellY = cell / columnCount;
                if (cell == target) { end = key; break; }
                Point cellPoint = new Point(left + cellX * GRID, top + cellY * GRID);
                for (int direction = 0; direction < 4; direction++) {
                    int nextX = cellX + deltaX[direction], nextY = cellY + deltaY[direction];
                    if (nextX < 0 || nextX >= columnCount || nextY < 0 || nextY >= rowCount) continue;
                    Point neighborPoint = new Point(left + nextX * GRID, top + nextY * GRID);
                    if (blocked(cellPoint, neighborPoint, parent, child)) continue;
                    int next = (nextY * columnCount + nextX) * 4 + direction;
                    double value = visit.cost + GRID + (direction == key % 4 ? 0 : 18);
                    if (value >= cost[next]) continue;
                    cost[next] = value; previous[next] = key;
                    queue.add(new Visit(next, value, value + Math.abs(neighborPoint.coordinateX - secondPoint.coordinateX) + Math.abs(neighborPoint.coordinateY - secondPoint.coordinateY)));
                }
            }
            if (end < 0) throw new IllegalStateException("No collision-free imprint route: "
                    + (parent<0?"stem":specs.get(parent).techniqueId)+" -> "+specs.get(child).techniqueId);
            List<Point> result = new ArrayList<>();
            for (int key = end; key >= 0; key = previous[key]) {
                int cell = key / 4; result.add(new Point(left + cell % columnCount * GRID, top + cell / columnCount * GRID));
            }
            Collections.reverse(result); return simplify(result);
        }
        void roots(List<Edge> edges) {
            boolean[] hasParent = new boolean[specs.size()]; for (Edge edge : edges) hasParent[edge.destination] = true;
            int[] component = new int[specs.size()];
            for (int nodeIndex=0;nodeIndex<component.length;nodeIndex++) component[nodeIndex]=nodeIndex;
            for (int pass=0;pass<specs.size();pass++) for (Edge edge:edges) {
                int componentId=Math.min(component[edge.from],component[edge.destination]);component[edge.from]=componentId;component[edge.destination]=componentId;
            }
            for (int group = 0; group < 7; group++) {
                List<Integer> roots = new ArrayList<>();
                for (int nodeIndex = 0; nodeIndex < specs.size(); nodeIndex++) if (specs.get(nodeIndex).group == group && !hasParent[nodeIndex]) roots.add(nodeIndex);
                roots.sort(Comparator.comparingDouble(nodeIndex -> Math.hypot(coordinateX[nodeIndex], coordinateY[nodeIndex])));
                if (roots.isEmpty()) continue;
                int first = roots.remove(0);
                Point firstPoint = new Point(snap(ANCHORS[group][0] / MINIMUM_ZOOM), snap(ANCHORS[group][1] / MINIMUM_ZOOM));
                routes.add(new Route(-1, first, group, true, List.of(firstPoint, new Point(coordinateX[first], coordinateY[first]))));
                Set<Integer> attached = new HashSet<>(); attached.add(component[first]);
                roots.removeIf(nodeIndex -> attached.contains(component[nodeIndex]));
                while (!roots.isEmpty()) {
                    record Attachment(int root, int parent, Point point, double distance) { }
                    List<Attachment> choices = new ArrayList<>();
                    for (int root : roots) for (Route existingRoute : routes) {
                        if (existingRoute.group != group || !attached.contains(component[existingRoute.child])) continue;
                        for (int vertexIndex = existingRoute.parent == -1 ? 1 : 0; vertexIndex < existingRoute.coordinateX.length; vertexIndex++) {
                            Point point=new Point(existingRoute.coordinateX[vertexIndex],existingRoute.coordinateY[vertexIndex]);
                            int parent=vertexIndex==0?existingRoute.parent:vertexIndex==existingRoute.coordinateX.length-1?existingRoute.child:-2;
                            choices.add(new Attachment(root,parent,point,Math.hypot(coordinateX[root]-point.coordinateX,coordinateY[root]-point.coordinateY)));
                        }
                    }
                    choices.sort(Comparator.comparingDouble(Attachment::distance));
                    int bestRoot=-1;
                    for(Attachment choice:choices) {
                        decorative=true;activeStart=choice.point;activeGroup=group;activeJoint=null;
                        activeLane = group;
                        try {
                            List<Point> points=path(choice.point,new Point(coordinateX[choice.root],coordinateY[choice.root]),choice.parent,choice.root);
                            routes.add(new Route(choice.parent,choice.root,group,true,points));
                            bestRoot=choice.root;break;
                        } catch(IllegalStateException blocked) {
                            // A dependency cycle can enclose the nearest stem. Try its outer junction.
                        }
                    }
                    if(bestRoot<0) {
                        int skipped = roots.remove(0);
                        hidden.add("stem\u0000" + specs.get(skipped).techniqueId);
                        continue;
                    }
                    attached.add(component[bestRoot]);
                    roots.removeIf(nodeIndex -> attached.contains(component[nodeIndex]));
                }
            }
        }
    }
    private static boolean near(Point firstPoint, Point secondPoint) { return distance(firstPoint, secondPoint) < .01; }
    private static double distance(Point firstPoint, Point secondPoint) { return Math.hypot(firstPoint.coordinateX - secondPoint.coordinateX, firstPoint.coordinateY - secondPoint.coordinateY); }
    private static double cross(Point firstPoint, Point secondPoint, Point thirdPoint) { return (secondPoint.coordinateX - firstPoint.coordinateX) * (thirdPoint.coordinateY - firstPoint.coordinateY) - (secondPoint.coordinateY - firstPoint.coordinateY) * (thirdPoint.coordinateX - firstPoint.coordinateX); }
    private static boolean onSegment(Point firstPoint, Point secondPoint, Point point) {
        return Math.abs(cross(firstPoint,secondPoint,point))<.001 && point.coordinateX>=Math.min(firstPoint.coordinateX,secondPoint.coordinateX)-.001 && point.coordinateX<=Math.max(firstPoint.coordinateX,secondPoint.coordinateX)+.001
                && point.coordinateY>=Math.min(firstPoint.coordinateY,secondPoint.coordinateY)-.001 && point.coordinateY<=Math.max(firstPoint.coordinateY,secondPoint.coordinateY)+.001;
    }
    private static boolean intersects(Point firstPoint, Point secondPoint, Point thirdPoint, Point fourthPoint) {
        if (Math.max(firstPoint.coordinateX, secondPoint.coordinateX) + .001 < Math.min(thirdPoint.coordinateX, fourthPoint.coordinateX) || Math.max(thirdPoint.coordinateX, fourthPoint.coordinateX) + .001 < Math.min(firstPoint.coordinateX, secondPoint.coordinateX)
                || Math.max(firstPoint.coordinateY, secondPoint.coordinateY) + .001 < Math.min(thirdPoint.coordinateY, fourthPoint.coordinateY) || Math.max(thirdPoint.coordinateY, fourthPoint.coordinateY) + .001 < Math.min(firstPoint.coordinateY, secondPoint.coordinateY)) return false;
        return cross(firstPoint, secondPoint, thirdPoint) * cross(firstPoint, secondPoint, fourthPoint) <= .001 && cross(thirdPoint, fourthPoint, firstPoint) * cross(thirdPoint, fourthPoint, secondPoint) <= .001;
    }
    private static List<Point> simplify(List<Point> input) {
        List<Point> result = new ArrayList<>();
        for (Point point : input) {
            if (!result.isEmpty() && near(result.get(result.size() - 1), point)) continue;
            while (result.size() > 1 && Math.abs(cross(result.get(result.size() - 2), result.get(result.size() - 1), point)) < .001) result.remove(result.size() - 1);
            result.add(point);
        }
        return result;
    }
    private static double length(List<Point> points) {
        double length = (points.size() - 2) * 10;
        for (int pointIndex = 1; pointIndex < points.size(); pointIndex++) length += distance(points.get(pointIndex - 1), points.get(pointIndex));
        return length;
    }
    public static double[] clip(double startX, double startY, double endX, double endY, double left, double top, double right, double bottom) {
        double deltaX = endX - startX, deltaY = endY - startY, start = 0, end = 1;
        double[] coefficients = {-deltaX, deltaX, -deltaY, deltaY}, distances = {startX - left, right - startX, startY - top, bottom - startY};
        for (int sideIndex = 0; sideIndex < 4; sideIndex++) {
            if (Math.abs(coefficients[sideIndex]) < 1e-8) { if (distances[sideIndex] < 0) return null; }
            else {
                double ratio = distances[sideIndex] / coefficients[sideIndex];
                if (coefficients[sideIndex] < 0) start = Math.max(start, ratio); else end = Math.min(end, ratio);
                if (start > end) return null;
            }
        }
        return new double[]{start, end};
    }
    /** Temporary offline check. Remove after the imprint route regression is recorded. */
    public static void main(String[] arguments) {
        if (arguments.length != 0) throw new IllegalArgumentException("Imprint route check takes no arguments");
        com.bslx.XueXiMod.shu.ModTechniques.registerAll();
        List<Spec> specs = new ArrayList<>();
        for (com.bslx.XueXiMod.shu.Technique technique : com.bslx.XueXiMod.shu.TechniqueManager.playerCatalog()) {
            com.bslx.XueXiMod.player.LearningGraph.Node graph =
                    com.bslx.XueXiMod.player.LearningGraph.node(technique.getId());
            specs.add(new Spec(technique.getId(), ImprintTreeView.layoutGroup(technique),
                    technique.getName().length() * 9, 9, graph == null ? List.of() : graph.parentGroups()));
        }
        Layout layout = layout(specs);
        Map<String, Integer> ids = new HashMap<>();
        for (int nodeIndex = 0; nodeIndex < specs.size(); nodeIndex++) ids.put(specs.get(nodeIndex).techniqueId, nodeIndex);
        String[][] expected = {
                {"sword_flying_edge", "rule_sequential_amplify"},
                {"rule_dual_release", "rule_sequential_amplify"},
                {"sword_flying_edge", "trajectory_piercing"}
        };
        for (String[] edge : expected) {
            int parent = ids.get(edge[0]), child = ids.get(edge[1]);
            boolean routed = layout.routes.stream().anyMatch(route -> route.parent == parent && route.child == child);
            boolean hidden = layout.hiddenEdges.contains(edge[0] + "\u0000" + edge[1]);
            if (routed == hidden) throw new IllegalStateException(
                    edge[0] + " -> " + edge[1] + " routed=" + routed + " hidden=" + hidden);
            System.out.println(edge[0] + " -> " + edge[1] + (routed ? " ROUTED" : " HIDDEN"));
        }
        Spec blockedParent = new Spec("probe_parent", 0, 36, 9, List.of());
        Spec blockedChild = new Spec("probe_child", 3, 36, 9, List.of(List.of("probe_parent")));
        Layout blocked = layout(List.of(blockedParent, blockedChild));
        boolean probeEdge = blocked.routes.stream().anyMatch(route -> route.parent == 0 && route.child == 1);
        boolean probeHidden = blocked.hiddenEdges.contains("probe_parent\u0000probe_child");
        if (probeEdge || !probeHidden)
            throw new IllegalStateException("Opposite-sector probe did not hide its real edge: edge="
                    + probeEdge + " hidden=" + blocked.hiddenEdges);
        System.out.println("opposite-sector edge HIDDEN decorativeRoutes=" + blocked.routes.size());
        Spec wallParent = new Spec("wall_parent", 5, 36, 9, List.of());
        Spec wallChild = new Spec("wall_child", 5, 36, 9, List.of(List.of("wall_parent")));
        Spec wallBlock = new Spec("wall_block", 5, 360, 180, List.of());
        Layout walled = layout(List.of(wallParent, wallChild, wallBlock));
        boolean wallHidden = walled.hiddenEdges.contains("wall_parent\u0000wall_child");
        boolean wallRouted = walled.routes.stream().anyMatch(route -> route.parent == 0 && route.child == 1);
        if (wallRouted == wallHidden) throw new IllegalStateException(
                "Same-sector obstacle probe was ambiguous: routed=" + wallRouted + " hidden=" + wallHidden);
        System.out.println(wallHidden ? "same-sector obstacle HIDDEN" : "same-sector obstacle ROUTED");
        Spec laneParent = new Spec("lane_parent", 5, 36, 9, List.of());
        Spec laneChild = new Spec("lane_child", 6, 36, 9, List.of(List.of("lane_parent")));
        Layout lane = layout(List.of(laneParent, laneChild));
        boolean laneRouted = lane.routes.stream().anyMatch(route -> route.parent == 0 && route.child == 1);
        if (!laneRouted) throw new IllegalStateException("Adjacent empty sectors did not connect: " + lane.hiddenEdges);
        System.out.println("adjacent empty sectors ROUTED");
        if (com.bslx.XueXiMod.player.LearningGraph.node("rule_sequential_amplify").parentGroups().size() != 2)
            throw new IllegalStateException("Sequential amplify lost a logical prerequisite");
        String[] focus = {"sword_flying_edge", "sword_condensed_edge", "trajectory_piercing",
                "rule_sequential_amplify", "rule_dual_release", "rule_guided_release", "rule_triple_release"};
        for (String techniqueId : focus) {
            int index = ids.get(techniqueId);
            System.out.println(techniqueId + " group=" + specs.get(index).group
                    + " x=" + layout.coordinateX[index] + " y=" + layout.coordinateY[index]);
        }
        System.out.println(audit(specs, layout));
        System.out.println("hidden=" + layout.hiddenEdges);
    }

    public static String audit(List<Spec> specs, Layout layout) {
        int[] groups = new int[7]; double radius = 0; int overlaps = 0, altar = 0, hits = 0, crossings = 0;
        for (int nodeIndex = 0; nodeIndex < specs.size(); nodeIndex++) {
            groups[specs.get(nodeIndex).group]++; radius = Math.max(radius, Math.hypot(layout.coordinateX[nodeIndex], layout.coordinateY[nodeIndex]));
            if (altarHit(specs.get(nodeIndex), layout.coordinateX[nodeIndex], layout.coordinateY[nodeIndex], MINIMUM_ZOOM)) altar++;
            for (int otherIndex = 0; otherIndex < nodeIndex; otherIndex++) if (!separated(specs.get(nodeIndex), layout.coordinateX[nodeIndex], layout.coordinateY[nodeIndex], specs.get(otherIndex), layout.coordinateX[otherIndex], layout.coordinateY[otherIndex], MINIMUM_ZOOM)) overlaps++;
        }
        for (int routeIndex = 0; routeIndex < layout.routes.size(); routeIndex++) {
            Route existingRoute = layout.routes.get(routeIndex);
            for (int pointIndex = 1; pointIndex < existingRoute.coordinateX.length; pointIndex++) {
                Point firstPoint = new Point(existingRoute.coordinateX[pointIndex - 1], existingRoute.coordinateY[pointIndex - 1]), secondPoint = new Point(existingRoute.coordinateX[pointIndex], existingRoute.coordinateY[pointIndex]);
                for (int nodeIndex = 0; nodeIndex < specs.size(); nodeIndex++) {
                    if (nodeIndex == existingRoute.parent || nodeIndex == existingRoute.child) continue;
                    Spec spec = specs.get(nodeIndex); double halfSpan = halfWidth(spec) / MINIMUM_ZOOM;
                    if (clip(firstPoint.coordinateX, firstPoint.coordinateY, secondPoint.coordinateX, secondPoint.coordinateY, layout.coordinateX[nodeIndex] - halfSpan, layout.coordinateY[nodeIndex] - top(spec) / MINIMUM_ZOOM,
                            layout.coordinateX[nodeIndex] + halfSpan, layout.coordinateY[nodeIndex] + bottom(spec) / MINIMUM_ZOOM) != null) hits++;
                }
                for (int other = 0; other < routeIndex; other++) {
                    Route otherRoute = layout.routes.get(other);
                    for (int vertexIndex = 1; vertexIndex < otherRoute.coordinateX.length; vertexIndex++) {
                        Point thirdPoint = new Point(otherRoute.coordinateX[vertexIndex - 1], otherRoute.coordinateY[vertexIndex - 1]), fourthPoint = new Point(otherRoute.coordinateX[vertexIndex], otherRoute.coordinateY[vertexIndex]);
                        if (cross(firstPoint, secondPoint, thirdPoint) * cross(firstPoint, secondPoint, fourthPoint) < -.001 && cross(thirdPoint, fourthPoint, firstPoint) * cross(thirdPoint, fourthPoint, secondPoint) < -.001) crossings++;
                    }
                }
            }
        }
        return "nodes=" + specs.size() + " groups=" + Arrays.toString(groups) + " maxRadius=" + radius
                + " rawEdges=" + layout.rawEdges + " uniqueEdges=" + layout.uniqueEdges + " routes=" + layout.routes.size()
                + " minZoom=" + MINIMUM_ZOOM + " maxZoom=" + MAXIMUM_ZOOM + " overlaps=" + overlaps + " altar=" + altar
                + " nodeHits=" + hits + " crossings=" + crossings;
    }
}

