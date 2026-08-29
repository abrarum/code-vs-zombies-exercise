# Code vs Zombies Exercise

A Java solution for CodinGame's Code vs Zombies challenge, developed through a documented AI-assisted process.

The final version uses survival-first targeting, exact score simulation, equivalent-zombie deduplication, and a tested performance fix for the 100 ms turn limit.
A later beam-search experiment was rejected after it regressed three CodinGame tests, and the last working scoring-aware version was restored.

## Repository files

- [`Player.java`](Player.java) - final CodinGame submission
- [`PlayerTest.java`](PlayerTest.java) - regression, scoring, and runtime tests
- [`code-vs-zombies.rtf`](code-vs-zombies.rtf) - supplied challenge rules and starter code

## AI transcript

- Challenge: CodinGame Code vs Zombies
- Model name: GPT-5.6 Sol

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

I m working on codinggame code vs zombies challenge.
Attached is the explanation and rules.
Dont solve it yet.
Can you rewrite the rules and order of turns in simpler terms so I can check that I understood them correctly?

<img src="assets/ai-banner.svg" alt="AI" width="100%">

You control Ash on a `16,000 × 9,000` map.
The aim is to kill every zombie while keeping at least one non-Ash human alive.

### Movement and combat

- Each turn, you output one destination: `targetX targetY`.
- Ash moves up to `1,000` units toward it.
  - If the destination is closer than `1,000`, Ash stops exactly there.
- Each zombie moves up to `400` units per turn toward the closest human.
  - Ash counts as a human when zombies choose a target.
  - The other humans never move.
- After movement, Ash automatically kills every zombie within `2,000` units.
- Multiple zombies can stand on the same coordinate.

### Exact turn order

Given the positions supplied in the current input:

1. You output Ash’s target coordinate.
2. Every zombie moves toward its closest human, including Ash.
3. Ash moves toward your chosen coordinate.
4. Ash kills all zombies within his `2,000`-unit range.
5. Any surviving zombie sharing a coordinate with a non-Ash human eats that human.
6. The next turn’s updated state is sent to your program.

The important consequence is that shooting happens before eating.
If a zombie reaches a human but ends the turn within Ash’s range, Ash destroys it before it can eat that human.

### Winning and losing

- You win the test case when every zombie is dead and at least one other human remains alive.
- You lose and receive `0` for that test case if every non-Ash human is killed.
- Ash himself is not counted among the humans that must survive.

### Scoring

For each zombie killed:

```text
base points = 10 × (number of living non-Ash humans)²
```

If Ash kills several zombies on the same turn, combo multipliers apply in this order:

```text
1st zombie: ×1
2nd zombie: ×2
3rd zombie: ×3
4th zombie: ×5
5th zombie: ×8
...
```

So preserving humans increases the base value quadratically, while killing several zombies on one turn creates a Fibonacci-based combo.

### Coordinates and rounding

- Coordinates are always whole numbers.
- When movement would produce decimals, both resulting coordinates are rounded down.
- For example, `(282.843, 282.843)` becomes `(282, 282)`.
- The input already gives each zombie’s predicted next coordinate, so you do not have to reproduce that rounding merely to know where it will move next.

### Input supplied each turn

You receive:

1. Ash’s current `x y`.
2. The number of living non-Ash humans.
3. Each human’s ID and position.
4. The number of remaining zombies.
5. Each zombie’s:
   - ID
   - current position
   - predicted position after its next move

You then have at most `100 ms` to print Ash’s next destination.

That is the complete rules model, without getting into how to choose the destination.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

Looks like its all about balancing saving humans against killing zombies and scoring points.
What are the main decisions or tradeoffs in this problem?
Please identify and keep it conceptual for now\..

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Exactly.
The core challenge is choosing where Ash should be now while anticipating what that position enables or prevents over the next few turns.

The main conceptual trade-offs are:

1. **Saving a threatened human vs killing easier zombies**

   A nearby zombie may be easy to kill, but another zombie could be only a few turns away from a human.
   You must decide which threats are urgent and which can wait.

2. **Immediate kills vs better positioning**

   Ash might kill one zombie this turn, or move somewhere that allows him to kill several zombies together on a later turn.
   Waiting can improve the combo, but it also gives zombies more time to reach humans.

3. **Preserving humans vs building kill combos**

   More surviving humans greatly increases every kill’s base score because the human count is squared.
   Large same-turn kill combos also multiply points.
   Sometimes these goals align, but sometimes chasing a combo risks losing a human.

4. **Protecting the most endangered human vs protecting the group**

   A single isolated human may require Ash to travel far away.
   Saving that person could leave a larger cluster exposed.
   The decision is about the overall survival state, not automatically saving whoever is attacked first.

5. **Following zombies vs intercepting them**

   Chasing a zombie’s current position may be inefficient because it keeps moving.
   Ash often needs to think about where the zombie and Ash can meet before the zombie reaches its target.

6. **Reacting to the current target vs anticipating target changes**

   Zombies always pursue the closest human, including Ash.
   As everyone moves, a zombie may switch targets.
   Ash’s movement can therefore alter zombie behavior, sometimes deliberately drawing a zombie away from another human.

7. **Using Ash as a shooter vs using Ash as bait**

   Ash’s position affects both his firing range and which human a zombie considers closest.
   Moving toward a zombie can protect someone by threatening the zombie, attracting it toward Ash, or both.

8. **Saving every human vs securing a safe victory**

   Only one non-Ash human must survive to win.
   Trying to save an unreachable human may cause Ash to lose humans who were still savable.
   For score, saving everyone is desirable, but survival feasibility comes first.

9. **Short-term certainty vs long-term opportunity**

   A guaranteed safe kill may be less valuable than a move that could produce a large future payoff.
   The farther ahead you plan, however, the more zombie target changes and interactions you must account for.

10. **Choosing among several feasible rescues**

   Ash may be able to save multiple humans, but not all of them.
   The meaningful comparison is not just distance.
   It includes how many turns remain, how many zombies threaten each human, and where Ash will end up afterward.

A useful conceptual priority is:

```text
Avoid losing the game
    ↓
Save humans who are actually reachable
    ↓
Maintain a strong position for future threats
    ↓
Maximize simultaneous kills and score
```

So the problem is not simply “shoot the nearest zombie.”
It is a repeated decision about urgency, reachability, positioning, and future value.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

Priority is human.
if all humans are killed, game ends.
To keep things simple, lets create a baseline in which we focus on saving human by killing a zombie that is closest to killing a human, rather than the zombie closest to ash.
priority would be to save human that is prone to be killed first.
Is this a good baseline?
Give counter examples if theres a better way to start with?

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Yes, it is a sensible first baseline and much better than targeting the zombie closest to Ash.

The important refinement is:

> Prioritize the earliest threatened human who is still savable, not simply the zombie closest to a human.

Measure urgency in turns until death, rather than raw distance.

### Why the basic rule can fail

1. **The most endangered human may already be impossible to save**

   Example:

   - Human A will die this turn on the far side of the map.
   - Human B will die in three turns, but Ash can reach B in time.

   Chasing Human A’s zombie wastes the only opportunity to save Human B.
   An unsavable human should not consume Ash’s movement.

2. **Killing one zombie may not actually save the human**

   Suppose two zombies are approaching the same human:

   - Zombie 1 arrives in one turn.
   - Zombie 2 arrives in two turns.

   Killing Zombie 1 is only useful if Ash can also handle Zombie 2.
   Otherwise, Ash may spend several turns protecting a human who still dies, while neglecting another human who could have survived.

3. **The closest zombie may not be targeting that human**

   Zombies include Ash when choosing their closest target.
   A zombie physically near a human might actually be following Ash.
   Current distance alone can therefore overstate the danger.

4. **Saving one human can expose several others**

   The earliest threatened human might be isolated.
   Moving far away to save them could leave a cluster of humans unprotected.
   Saving one now is not necessarily worthwhile if it causes two or three preventable deaths shortly afterward.

5. **Targeting a zombie is not the same as choosing the best interception point**

   Moving directly toward the urgent zombie may leave Ash badly positioned.
   A different destination might still kill that zombie before the deadline while also covering another threat.

6. **Zombie targeting can change**

   As Ash moves, Ash may become the closest target.
   That can draw a zombie away from a human.
   A baseline that assumes every zombie continues on its current path can misjudge both danger and rescue timing.

### A stronger simple baseline

Keep the human-first idea, but frame each decision like this:

1. Estimate when each human will be killed.
2. Determine whether Ash can intervene by that turn.
3. Ignore threats that are already impossible to stop.
4. Prioritize the savable human with the earliest death deadline.
5. Check all zombies threatening that human, not just the nearest one.
6. Choose a move that actually changes the human’s outcome from “dies” to “survives.”
7. If several rescues are possible, prefer the one that leaves Ash well positioned for the next threat.

A useful conceptual quantity is **rescue slack**:

```text
rescue slack = human death turn - Ash interception turn
```

- Negative slack: the rescue is impossible.
- Zero slack: Ash must act perfectly and kill the zombie on the same turn it reaches the human.
- Positive slack: Ash has some flexibility.

So I would describe the baseline as:

> Protect the earliest endangered human that Ash can genuinely save, by neutralizing every immediate threat to that human.

That remains simple, prioritizes survival, and avoids the biggest weakness of blindly chasing the zombie with the shortest human-kill time.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

Yep ignore humans that ash cant save in time so basically calculate this in every turn, then focus on the savable human who will be killed first.
Before coding, how can we work out whether ash can save someone, considering the speed, shooting range, and order of turn?
Please explain with one small example and keep it short!

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Treat it as a race between two turn counts:

1. **Death turn:** Project the zombie forward `400` units each turn until it reaches the human.
2. **Kill turn:** Project Ash forward up to `1,000` units each turn and find the earliest turn when Ash can finish within `2,000` units of the zombies new position.
3. Ash can save the human when:

```text
kill turn <= death turn
```

Equality is enough because Ash shoots before zombies eat.

### Small example

On a straight line:

```text
Ash:    0
Zombie: 2800
Human:  4000
```

The zombie needs three turns to reach the human:

```text
Turn 1: 3200
Turn 2: 3600
Turn 3: 4000  <- would eat human
```

Ash moves toward it:

```text
Turn 1: Ash at 1000, zombie at 3200 -> distance 2200, no shot
Turn 2: Ash at 2000, zombie at 3600 -> distance 1600, zombie dies
```

Ash kills it on turn 2, before its turn-3 deadline, so the human is savable.

Because targets can change, this should be recalculated from the current state every turn.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

that makes sense for the simple example but it assumes the zombie keeps moving toward the same human.
Zombies can switch targets.
to keep it simple, should we simulate a few turns ahead, or just recalculate step by step?

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Use a hybrid approach:

> Simulate ahead for planning, but throw away the plan and recalculate after every real turn.

This is often called rolling-horizon planning.

During each simulation turn:

1. Every zombie selects its currently closest target, including Ash.
2. Zombies move.
3. Ash moves according to the candidate rescue path.
4. Ash shoots.
5. Surviving zombies eat humans.
6. Targets are recalculated for the next simulated turn.

Simulate until one of these happens:

- Ash kills the threatening zombie.
- The human dies.
- The zombie switches to Ash or another human.
- You reach a reasonable safety limit.

Then execute only the first Ash move.
On the next real turn, rebuild the simulation using the new input.

Pure step-by-step reaction is simpler, but it can discover too late that a human was not savable.
A short simulation plus replanning gives foresight without requiring one perfect long-term plan.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

for the first version, lets focus on survival first and optimize it later.
Before coding, summarise the logic and lay down the plan in a few steps concisely.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

### Survival-first baseline

1. **Read the current state**
   - Store Ash, all living humans, and all zombies.

2. **Project the danger**
   - Simulate turns using the exact order: zombies move, Ash moves, Ash shoots, zombies eat.
   - Recalculate every zombie’s closest target each simulated turn.

3. **Test possible rescues**
   - For each threatened human, simulate Ash pursuing its most urgent zombie.
   - A rescue is possible if Ash kills the threat before or on the turn the human would die.
   - Confirm that another zombie does not kill that human anyway.

4. **Choose the priority**
   - Ignore humans who cannot be saved.
   - Select the savable human with the earliest projected death.
   - Target the zombie responsible for that deadline.

5. **Make one move**
   - Output the first move toward the chosen interception.
   - Do not commit to the entire simulated path.

6. **Recalculate next turn**
   - Use the new real positions and repeat everything.
   - If no rescue is possible, attack the most immediately dangerous reachable zombie.

For version one, ignore scoring and combos completely.
Success means keeping as many humans alive as the baseline can manage and, above all, preventing every human from dying.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

looks good.
please implement in java using input and output format (attached in rtf file).
Give me a complete program that I can paste directly into the editor.
Also keep it within the 100 ms turn limit.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

This is a survival-first baseline.
It projects human deaths, tests direct rescues in deadline order, ignores unsavable humans, and recalculates everything each real turn.

It uses a fast input reader, primitive arrays, and a maximum 50-turn horizon.
I could not run `javac` locally because this machine has no Java runtime installed, but I completed structural checks on the source.

[code omitted - submitted separately]

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

Current code passed all the tests.
lets verify the correctness of the code with the parameters mentioned in the rules.
Print me the rules you see and piece of code that suffices it as well so I can verify.
Also present your judgement and keep it concise.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

The game mechanics are implemented correctly.
The strategy remains intentionally heuristic.

| Rule | Satisfying code | Judgment |
|---|---|---|
| Ash moves at most `1000` | `ASH_SPEED = 1000` and `moveToward(..., ASH_SPEED)` | Correct |
| Zombies move at most `400` | `ZOMBIE_SPEED = 400` and `moveToward(..., ZOMBIE_SPEED)` | Correct |
| Zombies target the closest human, including Ash | Starts with Ash as target, then replaces it when `distance < bestDistance` | Correct, except exact target-distance ties are unspecified by the rules |
| Use supplied next zombie position | `givenNextZombieX/Y` is used on the first simulated turn | Correct |
| Ash kills every zombie within `2000` | `distanceSquared(...) <= 2000L * 2000L` | Correct, including exactly `2000` |
| Humans do not move | Human coordinates are never modified | Correct |
| Turn order: zombies, Ash, shooting, eating | Implemented in that exact order inside `step()` | Correct |
| Zombies eat humans sharing coordinates | Compares zombie and human `x/y` after shooting | Correct |
| Multiple zombies may share coordinates | No collision or occupancy restriction | Correct |
| Decimal positions are rounded down | `Math.floor(x + dx * scale)` | Correct |
| Output one valid target coordinate | Prints a zombie’s supplied next position or Ash’s current position | Correct |
| Recalculate each real turn | The entire model is rebuilt inside `while (true)` | Correct |
| Save the earliest savable human | Death events are processed chronologically and accepted only when `targetKillTurn <= event.turn` | Correct for this baseline |
| Response within `100 ms` | Fast buffered input, squared-distance comparisons, cached results, 50-turn bound | Reasonable, and supported by passing the tests |
| Fibonacci scoring | No scoring calculation | Intentionally omitted |

The key deadline check is:

[code omitted - submitted separately]

The exact turn order is:

[code omitted - submitted separately]

Judgment: the rules simulation is sound and the passing tests reinforce that.
The remaining limitations are strategic, not rule violations: the `50`-turn horizon, direct-pursuit candidates only, passive initial threat forecast, unspecified equal-distance tie handling, and no score optimization.
It is a solid survival-first baseline, but it cannot guarantee the maximum possible survivors on every hidden arrangement.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

lets test the edge cases and worst-case runtime instead of relying only on the visible tests.
add a small test, run it, and show expected versus actual results.
Avoid changing the strategy or code.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Added `work/PlayerTest.java`; `Player.java` was unchanged.

| Test | Expected | Actual | Time |
|---|---:|---:|---:|
| Kill at exactly 2,000 before eating | `3000 0` | `3000 0` | 9.178 ms |
| Ignore unsavable first human | `0 5800` | `0 5800` | 0.085 ms |
| 99 humans, 99 zombies, first run | `400 0` | `400 0` | 149.975 ms |
| Same stress turn, warmed runs | `400 0` | `400 0` | 84.956-85.316 ms |

Judgment:

- All functional edge cases passed.
- Movement range, shooting boundary, turn order, and unsavable-human selection behaved correctly.
- Steady-state stress performance remains below 100 ms.
- The first pathological maximum-size turn exceeded 100 ms, so the code is not strictly guaranteed to meet the limit before JVM optimization warms up.
- No strategy or solution code was changed.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

100ms is a constraint defined in rules!
Lets fix this.
Check whether that time comes from the game logic or test.
Test that independtly and if it occurs again, suggest a fix, and test again.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

The slowdown came from game logic, not the test harness.

### Diagnosis

| Measurement | Before | After |
|---|---:|---:|
| Isolated `chooseTarget`, first run | 137.433 ms | 12.079 ms |
| End-to-end 99×99 stress turn | 149.975 ms | 9.618 ms |
| Warm stress turns | ~85 ms | 4.096-7.465 ms |

### Fix

When several zombies have the same supplied next position, pursuing any of them produces the same move and simulation.
The code now simulates only one equivalent candidate:

[code omitted - submitted separately]

### Regression results

| Test | Expected | Actual |
|---|---:|---:|
| Shoot at exactly 2,000 before eating | `3000 0` | `3000 0` |
| Ignore unsavable first human | `0 5800` | `0 5800` |
| 99 humans and 99 zombies | `400 0` | `400 0` |

All tests pass.
The strategy is unchanged, and the constructed maximum-size stress case is now comfortably below the 100 ms constraint.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

Can you print the final java code with fix here.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

[code omitted - submitted separately]

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

perfect.
This code passes all tests again and is the latest working version.
Lets optimize the code to score maximum points without violating the constraints.
as the rules say:

- A zombie is worth the number of humans still alive squared **x10**, not including Ash.
- If several zombies are destroyed during on the same round, the nth zombie killed's worth is multiplied by the (n+2)th number of the [**Fibonnacci sequence**](https://wikipedia.org/wiki/Fibonacci_number) (1, 2, 3, 5, 8, and so on).
As a consequence, you should kill the maximum amount of zombies during a same turn.

Review the above scoring rules and suggest the changes with the highest likely impact.
Dont change the code yet.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

The scoring objective should be:

```text
turnScore = 10 × humansAlive² × comboTotal[zombiesKilledThisTurn]
```

Where:

```text
kills:       1  2  3  4  5  6
multipliers: 1  2  3  5  8  13
combo total: 1  3  6  11 19 32
```

The multipliers follow the usual recurrence where each Fibonacci number is the sum of the previous two.
[Fibonacci sequence](https://en.wikipedia.org/wiki/Fibonacci_number)

## Highest-impact changes

1. **Add exact scoring to simulations**

   The current code chooses the earliest savable human.
   Instead, every simulated action should accumulate the real score.

   Completely losing remains invalid, but among surviving outcomes choose the highest projected score.
   Human preservation remains naturally valuable because of the squared multiplier.

2. **Generate cluster destinations**

   Currently Ash moves toward one zombie’s next position.
   This misses locations where Ash could cover several zombies within his `2,000` radius.

   Generate candidate destinations from:

   - Projected zombie positions
   - Centers of nearby zombie groups
   - Circle-intersection points capable of covering two or more zombies
   - The reachable point closest to each promising cluster

   This is probably the single largest scoring improvement.

3. **Use short beam search**

   Simulate several candidate moves over roughly 4-8 turns, retain only the best 30-60 states at each depth, and execute the first move of the best sequence.

   Rank states by:

   ```text
   accumulated score
   + reachable future combo potential
   + human survival value
   - imminent human-death risk
   ```

4. **Allow safe combo setup**

   When no human is in immediate danger, Ash should sometimes position near where zombies will converge instead of killing one immediately.
   This can turn several separate kills into one Fibonacci combo.

5. **Use an explicit time guard**

   Stop searching around `80-90 ms` and return the best fully evaluated action.
   Retain the current direct-rescue action as a guaranteed fallback.

6. **Precompute combo values**

   Store Fibonacci multipliers and cumulative combo totals once.
   Use `double` or saturating arithmetic because theoretical scores with many simultaneous kills can exceed `long`.

## Judgment

The best next step is not merely adding score to the current target selection.
The largest gain should come from combining:

1. Exact scoring
2. Cluster-oriented destinations
3. Time-bounded beam search

The critical balance is that combos grow rapidly, but losing humans reduces every later kill through the squared human multiplier.
Therefore the solver should evaluate the full trade-off rather than always saving every human or always taking the largest immediate combo.
No code has been changed yet.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

The current game scores 56780 across all tests.
lets improve one thing at a time so we can see what actually helps.
Lets simulate by scoring moves using the same game formula/constraints.
Implement it, also test the correctness as well.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Implemented one isolated improvement: exact score calculation inside the existing simulations.

What changed:

- Score is calculated after shooting and before humans are eaten.
- Multiple kills use cumulative Fibonacci multipliers: `1, 3, 6, 11, 19...`, derived from the standard [Fibonacci recurrence](https://en.wikipedia.org/wiki/Fibonacci_number).
- Survival priority and candidate generation remain unchanged.
- Between candidates saving the same number of humans, the higher simulated score now wins.
- Kill timing remains the final tie-breaker.

Tests:

| Case | Expected | Actual |
|---|---:|---:|
| 3 humans, 1 kill | 90 | 90 |
| 3 humans, 2 kills | 270 | 270 |
| 3 humans, 4 kills | 990 | 990 |
| 2 humans, 5 kills | 760 | 760 |
| Score before same-turn eating | 40 | 40 |
| Unsavable-human regression | `0 5800` | `0 5800` |
| 99×99 runtime | `<100 ms` | `9.545 ms` cold |

All tests pass.
The next useful evidence is the new CodinGame total compared with the previous `56,780`.
Because move candidates are unchanged, any score difference comes specifically from scoring-aware selection.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

Can you attach the code.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

[code omitted - submitted separately]

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

The leaderboard score is 1763840 while our current score is 57680.
That gap suggests the current strategy is too limited and is not just missing a small optimisation.
We need to improve our positioning with searching several moves ahead.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Implemented multi-turn positioning search.

Changes:

- Six-turn beam search
- Best 28 states retained per depth
- Maximum 14 actions evaluated per state
- Candidates include zombies, humans, cluster centers, and pair midpoints
- Exact score and human survival evaluated
- Existing survival move retained as fallback
- Hard 85 ms search deadline

Key positioning test:

| Strategy | Action | Kills | Score |
|---|---:|---:|---:|
| Previous direct rescue | Attacking zombie | 2 | 120 |
| Beam search | `5000 3900` | 3 | 240 |

Expected `5000 3900`, actual `5000 3900`.

All regressions pass.
The 99-human/99-zombie stress turn took `59.888 ms` cold and approximately `23-32 ms` warm.

[Download updated Player.java](Player.java)

The next meaningful measurement is its CodinGame score against `57,680`.

---

<img src="assets/abrar-banner.svg" alt="ABRAR" width="100%">

the beam search fails 3 tests: cross, horde, and split sec reflex zombie attack.
Lets treat this as regression, and restore last working version.

<img src="assets/ai-banner.svg" alt="AI" width="100%">

Restored the last working scoring-aware survival version.

Removed:

- Beam search
- Cluster and midpoint positioning
- Multi-turn search heuristics
- Beam-specific regression test

Retained:

- Exact scoring formula
- Survival-first targeting
- Equivalent-zombie deduplication
- 100 ms performance fix

All pre-beam tests pass.
The cold 99×99 stress turn is back to `9.918 ms`.

[Download restored Player.java](Player.java)
