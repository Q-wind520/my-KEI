package top.qwind.mykei.action;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class WalkPathfinderTest {
    private static WalkPathfinder.World gridWorld(Set<BlockPos> blocked) {
        return pos -> {
            List<BlockPos> out = new ArrayList<>();
            for (int[] d : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                BlockPos next = pos.offset(d[0], 0, d[1]);
                if (!blocked.contains(next)) out.add(next);
            }
            return out;
        };
    }

    @Test
    void findsShortestPathAroundObstacle() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos goal = new BlockPos(2, 64, 0);
        WalkPathfinder.World world = gridWorld(Set.of(new BlockPos(1, 64, 0)));
        WalkPathfinder.Result result = WalkPathfinder.find(world, start, goal, 100, 20);
        assertTrue(result.found());
        assertEquals(start, result.path().get(0));
        assertEquals(goal, result.path().get(result.path().size() - 1));
        assertEquals(4, result.path().size() - 1);
        for (BlockPos pos : result.path()) {
            assertNotEquals(new BlockPos(1, 64, 0), pos);
        }
    }

    @Test
    void returnsNotFoundWhenUnreachableOrOverStepLimit() {
        BlockPos start = new BlockPos(0, 64, 0);
        BlockPos goal = new BlockPos(2, 64, 0);
        java.util.Set<BlockPos> wall = new java.util.HashSet<>();
        wall.add(new BlockPos(1, 64, 0));
        wall.add(new BlockPos(-1, 64, 0));
        wall.add(new BlockPos(0, 64, 1));
        wall.add(new BlockPos(0, 64, -1));
        WalkPathfinder.World walled = gridWorld(wall);
        assertFalse(WalkPathfinder.find(walled, start, goal, 1000, 50).found());
        WalkPathfinder.World open = gridWorld(Set.of());
        assertFalse(WalkPathfinder.find(open, start, new BlockPos(10, 64, 0), 500, 3).found());
        assertTrue(WalkPathfinder.find(open, start, start, 10, 10).found());
    }
}
