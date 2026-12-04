# Battery: charger check + real time-left — short design

## Why
The owner wants Battery features that are advanced but understood at a glance. Chosen: charger & cable check, real time-left.
No new cards (the owner dislikes clutter): both go into cards that already exist.

## Approaches
- **A. Upgrade existing cards (chosen).** Charger verdict inside "Live power"; time-left in the top card.
- B. New "Charger" and "Time left" cards. Rejected: duplicates the numbers the Live power card and top card already show.

## Charger & cable check (Live power card)
- While plugged in, watts are read every 2 s (already). Readings in the first 5 s after plugging are ignored (ramp-up).
- After 20 s of readings: the median watts gives one word: Fast ≥ 15 W, Normal ≥ 7.5 W, Slow ≥ 2.5 W, Very slow below
  ("cable or charger may be faulty, or it's a computer's USB port").
- At 80 % or above, or 40 °C or above, the phone slows charging on purpose: no verdict, say so and suggest checking below 80 %.
- Shows the highest speed seen in this charge.

## Real time-left (top card)
- Off the charger: big "9 h 20 min left" (to 0 %), under it "Charge by 4:30 PM" (20 %).
  Pace = live drain (mA ÷ full-charge mAh) blended 30/70 with the usual unplugged pace of the last 7 days; either alone if the other is missing.
- Charging: "80% in 25 min" (below 80 %) plus Full in — Android's figure, else Veyl's own (80→100 % at half speed).
- Falls back to today's wording when nothing is known.

## Testing
Unit tests for verdict thresholds, the throttled case, the warm-up wait, blended pace, charge-to-80 and fallbacks. Phone test after the owner signs.
