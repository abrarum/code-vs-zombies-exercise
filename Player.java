import java.io.BufferedInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Survival-first baseline for CodinGame's Code vs Zombies.
 */
class Player {
    private static final int ASH_SPEED = 1000;
    private static final int ZOMBIE_SPEED = 400;
    private static final long ASH_RANGE_SQUARED = 2000L * 2000L;
    private static final int SIMULATION_TURNS = 50;
    private static final double[] COMBO_TOTAL = buildComboTotals(100);

    public static void main(String[] args) throws Exception {
        FastScanner in = new FastScanner();

        while (true) {
            int ashX = in.nextInt();
            if (ashX == Integer.MIN_VALUE) {
                return;
            }
            int ashY = in.nextInt();

            int humanCount = in.nextInt();
            int[] humanX = new int[humanCount];
            int[] humanY = new int[humanCount];
            for (int i = 0; i < humanCount; i++) {
                in.nextInt(); // humanId is not needed by this baseline
                humanX[i] = in.nextInt();
                humanY[i] = in.nextInt();
            }

            int zombieCount = in.nextInt();
            int[] zombieX = new int[zombieCount];
            int[] zombieY = new int[zombieCount];
            int[] zombieNextX = new int[zombieCount];
            int[] zombieNextY = new int[zombieCount];
            for (int i = 0; i < zombieCount; i++) {
                in.nextInt(); // zombieId is not needed because array indexes stay stable
                zombieX[i] = in.nextInt();
                zombieY[i] = in.nextInt();
                zombieNextX[i] = in.nextInt();
                zombieNextY[i] = in.nextInt();
            }

            InitialState initial = new InitialState(
                    ashX, ashY,
                    humanX, humanY,
                    zombieX, zombieY,
                    zombieNextX, zombieNextY
            );

            int targetZombie = chooseTarget(initial);
            if (targetZombie >= 0) {
                // Zombies move before Ash, so aim at the exact next position supplied by the game.
                System.out.println(zombieNextX[targetZombie] + " " + zombieNextY[targetZombie]);
            } else {
                // Standing still is the passive policy that the danger projection found safe.
                System.out.println(ashX + " " + ashY);
            }
        }
    }

    private static int chooseTarget(InitialState initial) {
        List<DeathEvent> projectedDeaths = projectPassiveDeaths(initial);
        if (projectedDeaths.isEmpty()) {
            return -1;
        }

        RescueResult[][] cachedResults = new RescueResult[SIMULATION_TURNS + 1][];

        // Events are naturally ordered by turn, so the first successful rescue
        // protects the earliest human that this baseline can save.
        for (DeathEvent event : projectedDeaths) {
            int bestZombieForEvent = -1;
            int bestSurvivors = -1;
            double bestScore = -1.0;
            int bestKillTurn = Integer.MAX_VALUE;

            for (int killerIndex = 0; killerIndex < event.killers.length; killerIndex++) {
                int zombie = event.killers[killerIndex];

                // Zombies with the same supplied next position produce the same
                // first action and remain co-located, so one simulation is enough.
                boolean equivalentCandidateAlreadyTested = false;
                for (int previousIndex = 0; previousIndex < killerIndex; previousIndex++) {
                    int previousZombie = event.killers[previousIndex];
                    if (initial.zombieNextX[zombie] == initial.zombieNextX[previousZombie]
                            && initial.zombieNextY[zombie]
                            == initial.zombieNextY[previousZombie]) {
                        equivalentCandidateAlreadyTested = true;
                        break;
                    }
                }
                if (equivalentCandidateAlreadyTested) {
                    continue;
                }

                if (cachedResults[event.turn] == null) {
                    cachedResults[event.turn] = new RescueResult[initial.zombieX.length];
                }
                RescueResult result = cachedResults[event.turn][zombie];
                if (result == null) {
                    result = simulatePursuit(initial, zombie, event.turn);
                    cachedResults[event.turn][zombie] = result;
                }

                boolean targetKilledInTime = result.targetKillTurn > 0
                        && result.targetKillTurn <= event.turn;
                boolean humanAliveAtDeadline = result.humanDeathTurn[event.human] == 0
                        || result.humanDeathTurn[event.human] > event.turn;

                if (targetKilledInTime && humanAliveAtDeadline
                        && (result.survivorsAtEnd > bestSurvivors
                        || (result.survivorsAtEnd == bestSurvivors
                        && (result.score > bestScore
                        || (result.score == bestScore
                        && result.targetKillTurn < bestKillTurn))))) {
                    bestZombieForEvent = zombie;
                    bestSurvivors = result.survivorsAtEnd;
                    bestScore = result.score;
                    bestKillTurn = result.targetKillTurn;
                }
            }

            if (bestZombieForEvent >= 0) {
                return bestZombieForEvent;
            }
        }

        // No projected human could be saved by the tested direct pursuits.
        return closestZombie(initial.ashX, initial.ashY, initial.zombieX, initial.zombieY);
    }

    private static List<DeathEvent> projectPassiveDeaths(InitialState initial) {
        World world = new World(initial);
        List<DeathEvent> events = new ArrayList<>();

        for (int turn = 1; turn <= SIMULATION_TURNS; turn++) {
            step(world, -1, turn, null, events);
            if (world.livingHumans == 0 || world.livingZombies == 0) {
                break;
            }
        }
        return events;
    }

    private static RescueResult simulatePursuit(
            InitialState initial,
            int targetZombie,
            int horizon
    ) {
        World world = new World(initial);
        int[] humanDeathTurn = new int[initial.humanX.length];
        int targetKillTurn = 0;

        for (int turn = 1; turn <= horizon; turn++) {
            boolean targetWasAlive = world.zombieAlive[targetZombie];
            step(world, targetZombie, turn, humanDeathTurn, null);

            if (targetWasAlive && !world.zombieAlive[targetZombie] && targetKillTurn == 0) {
                targetKillTurn = turn;
            }
            if (world.livingHumans == 0 || world.livingZombies == 0) {
                break;
            }
        }

        return new RescueResult(
                targetKillTurn,
                humanDeathTurn,
                world.livingHumans,
                world.score
        );
    }

    /** Executes the exact game order for one simulated turn. */
    private static void step(
            World world,
            int pursuitZombie,
            int turn,
            int[] humanDeathTurn,
            List<DeathEvent> deathEvents
    ) {
        // 1. All zombies choose from the same start-of-turn state and move together.
        for (int z = 0; z < world.zombieX.length; z++) {
            if (!world.zombieAlive[z]) {
                continue;
            }

            if (world.firstTurn) {
                // This is authoritative and also handles any referee tie-breaking.
                world.nextZombieX[z] = world.givenNextZombieX[z];
                world.nextZombieY[z] = world.givenNextZombieY[z];
                continue;
            }

            int targetX = world.ashX;
            int targetY = world.ashY;
            long bestDistance = distanceSquared(
                    world.zombieX[z], world.zombieY[z], targetX, targetY
            );

            for (int h = 0; h < world.humanX.length; h++) {
                if (!world.humanAlive[h]) {
                    continue;
                }
                long distance = distanceSquared(
                        world.zombieX[z], world.zombieY[z],
                        world.humanX[h], world.humanY[h]
                );
                if (distance < bestDistance) {
                    bestDistance = distance;
                    targetX = world.humanX[h];
                    targetY = world.humanY[h];
                }
            }

            long moved = moveToward(
                    world.zombieX[z], world.zombieY[z],
                    targetX, targetY,
                    ZOMBIE_SPEED
            );
            world.nextZombieX[z] = unpackX(moved);
            world.nextZombieY[z] = unpackY(moved);
        }

        for (int z = 0; z < world.zombieX.length; z++) {
            if (world.zombieAlive[z]) {
                world.zombieX[z] = world.nextZombieX[z];
                world.zombieY[z] = world.nextZombieY[z];
            }
        }
        world.firstTurn = false;

        // 2. Ash pursues the selected zombie's position after its move.
        if (pursuitZombie >= 0 && world.zombieAlive[pursuitZombie]) {
            long moved = moveToward(
                    world.ashX, world.ashY,
                    world.zombieX[pursuitZombie], world.zombieY[pursuitZombie],
                    ASH_SPEED
            );
            world.ashX = unpackX(moved);
            world.ashY = unpackY(moved);
        }

        // 3. Ash destroys every zombie in range and scores before humans are eaten.
        int humansAtShootingTime = world.livingHumans;
        int zombiesKilledThisTurn = 0;
        for (int z = 0; z < world.zombieX.length; z++) {
            if (world.zombieAlive[z]
                    && distanceSquared(
                    world.ashX, world.ashY,
                    world.zombieX[z], world.zombieY[z]
                    ) <= ASH_RANGE_SQUARED) {
                world.zombieAlive[z] = false;
                world.livingZombies--;
                zombiesKilledThisTurn++;
            }
        }
        world.score += scoreForKills(humansAtShootingTime, zombiesKilledThisTurn);

        // 4. Surviving zombies eat every human on the same coordinate.
        for (int h = 0; h < world.humanX.length; h++) {
            if (!world.humanAlive[h]) {
                continue;
            }

            int killerCount = 0;
            for (int z = 0; z < world.zombieX.length; z++) {
                if (world.zombieAlive[z]
                        && world.zombieX[z] == world.humanX[h]
                        && world.zombieY[z] == world.humanY[h]) {
                    killerCount++;
                }
            }

            if (killerCount == 0) {
                continue;
            }

            int[] killers = deathEvents == null ? null : new int[killerCount];
            if (killers != null) {
                int index = 0;
                for (int z = 0; z < world.zombieX.length; z++) {
                    if (world.zombieAlive[z]
                            && world.zombieX[z] == world.humanX[h]
                            && world.zombieY[z] == world.humanY[h]) {
                        killers[index++] = z;
                    }
                }
            }

            world.humanAlive[h] = false;
            world.livingHumans--;
            if (humanDeathTurn != null && humanDeathTurn[h] == 0) {
                humanDeathTurn[h] = turn;
            }
            if (deathEvents != null) {
                deathEvents.add(new DeathEvent(turn, h, killers));
            }
        }
    }

    private static int closestZombie(int ashX, int ashY, int[] zombieX, int[] zombieY) {
        int bestZombie = -1;
        long bestDistance = Long.MAX_VALUE;
        for (int z = 0; z < zombieX.length; z++) {
            long distance = distanceSquared(ashX, ashY, zombieX[z], zombieY[z]);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestZombie = z;
            }
        }
        return bestZombie;
    }

    private static long distanceSquared(int x1, int y1, int x2, int y2) {
        long dx = (long) x2 - x1;
        long dy = (long) y2 - y1;
        return dx * dx + dy * dy;
    }

    private static double scoreForKills(int humansAlive, int zombiesKilled) {
        return 10.0 * humansAlive * humansAlive * COMBO_TOTAL[zombiesKilled];
    }

    private static double[] buildComboTotals(int maximumKills) {
        double[] totals = new double[maximumKills + 1];
        double fibonacci = 1.0;
        double nextFibonacci = 2.0;

        for (int kills = 1; kills <= maximumKills; kills++) {
            totals[kills] = totals[kills - 1] + fibonacci;
            double following = fibonacci + nextFibonacci;
            fibonacci = nextFibonacci;
            nextFibonacci = following;
        }
        return totals;
    }

    private static long moveToward(int x, int y, int targetX, int targetY, int speed) {
        long dx = (long) targetX - x;
        long dy = (long) targetY - y;
        long distanceSquared = dx * dx + dy * dy;
        long speedSquared = (long) speed * speed;

        if (distanceSquared <= speedSquared) {
            return pack(targetX, targetY);
        }

        double scale = speed / Math.sqrt(distanceSquared);
        int nextX = (int) Math.floor(x + dx * scale);
        int nextY = (int) Math.floor(y + dy * scale);
        return pack(nextX, nextY);
    }

    private static long pack(int x, int y) {
        return ((long) x << 32) | (y & 0xffffffffL);
    }

    private static int unpackX(long packed) {
        return (int) (packed >> 32);
    }

    private static int unpackY(long packed) {
        return (int) packed;
    }

    private static final class InitialState {
        final int ashX;
        final int ashY;
        final int[] humanX;
        final int[] humanY;
        final int[] zombieX;
        final int[] zombieY;
        final int[] zombieNextX;
        final int[] zombieNextY;

        InitialState(
                int ashX,
                int ashY,
                int[] humanX,
                int[] humanY,
                int[] zombieX,
                int[] zombieY,
                int[] zombieNextX,
                int[] zombieNextY
        ) {
            this.ashX = ashX;
            this.ashY = ashY;
            this.humanX = humanX;
            this.humanY = humanY;
            this.zombieX = zombieX;
            this.zombieY = zombieY;
            this.zombieNextX = zombieNextX;
            this.zombieNextY = zombieNextY;
        }
    }

    private static final class World {
        int ashX;
        int ashY;
        final int[] humanX;
        final int[] humanY;
        final boolean[] humanAlive;
        final int[] zombieX;
        final int[] zombieY;
        final int[] nextZombieX;
        final int[] nextZombieY;
        final int[] givenNextZombieX;
        final int[] givenNextZombieY;
        final boolean[] zombieAlive;
        int livingHumans;
        int livingZombies;
        double score;
        boolean firstTurn = true;

        World(InitialState initial) {
            ashX = initial.ashX;
            ashY = initial.ashY;
            humanX = initial.humanX;
            humanY = initial.humanY;
            humanAlive = new boolean[humanX.length];
            for (int i = 0; i < humanAlive.length; i++) {
                humanAlive[i] = true;
            }

            zombieX = initial.zombieX.clone();
            zombieY = initial.zombieY.clone();
            nextZombieX = new int[zombieX.length];
            nextZombieY = new int[zombieY.length];
            givenNextZombieX = initial.zombieNextX;
            givenNextZombieY = initial.zombieNextY;
            zombieAlive = new boolean[zombieX.length];
            for (int i = 0; i < zombieAlive.length; i++) {
                zombieAlive[i] = true;
            }

            livingHumans = humanX.length;
            livingZombies = zombieX.length;
        }

    }

    private static final class DeathEvent {
        final int turn;
        final int human;
        final int[] killers;

        DeathEvent(int turn, int human, int[] killers) {
            this.turn = turn;
            this.human = human;
            this.killers = killers;
        }
    }

    private static final class RescueResult {
        final int targetKillTurn;
        final int[] humanDeathTurn;
        final int survivorsAtEnd;
        final double score;

        RescueResult(
                int targetKillTurn,
                int[] humanDeathTurn,
                int survivorsAtEnd,
                double score
        ) {
            this.targetKillTurn = targetKillTurn;
            this.humanDeathTurn = humanDeathTurn;
            this.survivorsAtEnd = survivorsAtEnd;
            this.score = score;
        }
    }

    private static final class FastScanner {
        private final BufferedInputStream input = new BufferedInputStream(System.in);
        private final byte[] buffer = new byte[1 << 16];
        private int position;
        private int limit;

        int nextInt() throws IOException {
            int c;
            do {
                c = read();
                if (c == -1) {
                    return Integer.MIN_VALUE;
                }
            } while (c <= ' ');

            int sign = 1;
            if (c == '-') {
                sign = -1;
                c = read();
            }

            int value = 0;
            while (c > ' ') {
                value = value * 10 + (c - '0');
                c = read();
            }
            return value * sign;
        }

        private int read() throws IOException {
            if (position >= limit) {
                limit = input.read(buffer);
                position = 0;
                if (limit <= 0) {
                    return -1;
                }
            }
            return buffer[position++];
        }
    }
}
