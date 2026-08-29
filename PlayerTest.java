import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

class PlayerTest {
    public static void main(String[] args) throws Exception {
        testScore(3, 0, 0.0);
        testScore(3, 1, 90.0);
        testScore(3, 2, 270.0);
        testScore(3, 4, 990.0);
        testScore(2, 5, 760.0);
        testScoreBeforeEating();

        test(
                "shoots at exactly 2000 before zombie eats",
                "0 0\n"
                        + "1\n"
                        + "0 3000 0\n"
                        + "1\n"
                        + "0 2600 0 3000 0\n",
                "3000 0"
        );

        test(
                "ignores an unsavable first human",
                "0 0\n"
                        + "2\n"
                        + "0 15000 0\n"
                        + "1 0 5000\n"
                        + "2\n"
                        + "0 14600 0 15000 0\n"
                        + "1 0 6200 0 5800\n",
                "0 5800"
        );

        String stressInput = worstCaseInput();
        for (int run = 1; run <= 5; run++) {
            test(
                    "99 humans and 99 zombies stress turn, run " + run,
                    stressInput,
                    "400 0"
            );
        }
    }

    private static void testScore(
            int humans,
            int kills,
            double expected
    ) throws Exception {
        Method scoreForKills = Player.class.getDeclaredMethod(
                "scoreForKills",
                int.class,
                int.class
        );
        scoreForKills.setAccessible(true);
        double actual = (double) scoreForKills.invoke(null, humans, kills);
        boolean passed = Math.abs(expected - actual) < 0.0001;

        System.out.printf(
                "score with %d humans and %d kills%n"
                        + "  expected: %.1f%n"
                        + "  actual:   %.1f%n"
                        + "  result:   %s%n",
                humans,
                kills,
                expected,
                actual,
                passed ? "PASS" : "FAIL"
        );

        if (!passed) {
            throw new AssertionError("score formula test failed");
        }
    }

    private static void testScoreBeforeEating() throws Exception {
        Class<?> stateClass = Class.forName("Player$InitialState");
        Constructor<?> constructor = stateClass.getDeclaredConstructor(
                int.class,
                int.class,
                int[].class,
                int[].class,
                int[].class,
                int[].class,
                int[].class,
                int[].class
        );
        constructor.setAccessible(true);

        Object state = constructor.newInstance(
                0,
                0,
                new int[]{5000, 10000},
                new int[]{0, 0},
                new int[]{2400, 4600},
                new int[]{0, 0},
                new int[]{2000, 5000},
                new int[]{0, 0}
        );

        Method simulatePursuit = Player.class.getDeclaredMethod(
                "simulatePursuit",
                stateClass,
                int.class,
                int.class
        );
        simulatePursuit.setAccessible(true);
        Object result = simulatePursuit.invoke(null, state, 0, 1);

        Field scoreField = result.getClass().getDeclaredField("score");
        Field survivorsField = result.getClass().getDeclaredField("survivorsAtEnd");
        scoreField.setAccessible(true);
        survivorsField.setAccessible(true);

        double actualScore = scoreField.getDouble(result);
        int actualSurvivors = survivorsField.getInt(result);
        boolean passed = actualScore == 40.0 && actualSurvivors == 1;

        System.out.printf(
                "score is calculated before eating%n"
                        + "  expected: score 40.0, survivors 1%n"
                        + "  actual:   score %.1f, survivors %d%n"
                        + "  result:   %s%n",
                actualScore,
                actualSurvivors,
                passed ? "PASS" : "FAIL"
        );

        if (!passed) {
            throw new AssertionError("shooting-before-eating score test failed");
        }
    }

    private static void test(String name, String input, String expected) throws Exception {
        ByteArrayInputStream testInput = new ByteArrayInputStream(
                input.getBytes(StandardCharsets.UTF_8)
        );
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        PrintStream originalOut = System.out;

        long start = System.nanoTime();
        try {
            System.setIn(testInput);
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            Player.main(new String[0]);
        } finally {
            System.setOut(originalOut);
        }
        long elapsedNanos = System.nanoTime() - start;

        String actual = captured.toString(StandardCharsets.UTF_8).trim();
        double elapsedMillis = elapsedNanos / 1_000_000.0;
        boolean passed = expected.equals(actual);

        System.out.printf(
                "%s%n  expected: %s%n  actual:   %s%n  time:     %.3f ms%n  result:   %s%n",
                name,
                expected,
                actual,
                elapsedMillis,
                passed ? "PASS" : "FAIL"
        );

        if (!passed) {
            throw new AssertionError(name + " failed");
        }
    }

    private static String worstCaseInput() {
        StringBuilder input = new StringBuilder();
        input.append("15999 8999\n");
        input.append("99\n");

        for (int i = 0; i < 99; i++) {
            int x = i < 39 ? 400 * (i + 1) : 15999;
            int y = i < 39 ? 0 : i - 38;
            input.append(i).append(' ')
                    .append(x).append(' ')
                    .append(y).append('\n');
        }

        input.append("99\n");
        for (int i = 0; i < 99; i++) {
            input.append(i).append(" 0 0 400 0\n");
        }

        return input.toString();
    }
}
