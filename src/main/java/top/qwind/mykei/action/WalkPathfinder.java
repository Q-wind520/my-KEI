package top.qwind.mykei.action;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;

public final class WalkPathfinder {
    public interface World {
        List<BlockPos> neighbors(BlockPos feet);
    }

    public record Result(boolean found, List<BlockPos> path, int visited) {
        public static Result notFound(int visited) {
            return new Result(false, List.of(), visited);
        }
    }

    private record Node(BlockPos pos, int g, int f) {
    }

    private WalkPathfinder() {
    }

    public static Result find(World world, BlockPos start, BlockPos goal, int maxNodes, int maxSteps) {
        if (world == null || start == null || goal == null) {
            throw new IllegalArgumentException("Pathfinder requires start, goal and world");
        }
        if (start.equals(goal)) {
            return new Result(true, List.of(start), 0);
        }
        Map<BlockPos, BlockPos> parent = new HashMap<>();
        Map<BlockPos, Integer> bestG = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> {
            int cmp = Integer.compare(a.f, b.f);
            return cmp != 0 ? cmp : Integer.compare(a.g, b.g);
        });
        Set<BlockPos> closed = new HashSet<>();
        open.add(new Node(start, 0, distance(start, goal)));
        bestG.put(start, 0);
        int visited = 0;
        while (!open.isEmpty() && visited < maxNodes) {
            Node current = open.poll();
            if (closed.contains(current.pos)) {
                continue;
            }
            closed.add(current.pos);
            visited++;
            if (current.pos.equals(goal)) {
                List<BlockPos> path = new ArrayList<>();
                BlockPos cursor = goal;
                while (cursor != null) {
                    path.add(cursor);
                    cursor = parent.get(cursor);
                }
                Collections.reverse(path);
                if (path.size() - 1 > maxSteps) {
                    return Result.notFound(visited);
                }
                return new Result(true, List.copyOf(path), visited);
            }
            List<BlockPos> neighbors = world.neighbors(current.pos);
            if (neighbors == null) {
                continue;
            }
            for (BlockPos next : neighbors) {
                if (next == null || closed.contains(next)) {
                    continue;
                }
                int tentative = current.g + 1;
                Integer existing = bestG.get(next);
                if (existing != null && existing <= tentative) {
                    continue;
                }
                if (tentative > maxSteps) {
                    continue;
                }
                bestG.put(next, tentative);
                parent.put(next, current.pos);
                open.add(new Node(next, tentative, tentative + distance(next, goal)));
            }
        }
        return Result.notFound(visited);
    }

    private static int distance(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) + Math.abs(a.getY() - b.getY()) + Math.abs(a.getZ() - b.getZ());
    }
}
