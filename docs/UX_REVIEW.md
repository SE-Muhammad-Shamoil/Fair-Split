# Hamara Khata: UX review and design direction

Reviewed on a Redmi 9T (Android 12, dark mode, font scale 1.1) on 25 Nov 2026, against
Dribbble references for bill-splitting and roommate apps, published Splitwise critiques, and
Material 3 guidance.

## What the references do well

| Pattern | Seen in | Use in Hamara Khata |
|---|---|---|
| A big "hero" card with the one number that matters, then a soft sheet below it | Paperpillar split-bill shot | Home balance card |
| Pastel bento tiles per topic (rent, chores) instead of one dark block | "AI Roommate Expense & Chores" shot | Home: money tile + water tile |
| "Here's your house today" voice: warm, plain, second person | same | Home header |
| "Up next" card with one clear action | same | Water card |
| Avatar chips for "split with", amount under each | Paperpillar, Split-Ease kit | Add expense split section |
| Huge centred amount when entering money | most split-bill shots | Add expense |
| Pill buttons, 20–32dp corners, no hard outlines | all of the above | Whole app |

Splitwise critiques repeat three problems we should avoid: the add-expense button and form confuse
a third of users, the screen shows every option at once, and settle-up is hard to find.

## What's wrong now

### Visual ("too sharp")
1. **Hard outlines everywhere.** Text fields, chips and secondary buttons use 1dp outlines, so the
   screen reads as a grid of boxes.
2. **Small corners.** Cards are 12dp; inputs are 4dp. The references use 20–32dp.
3. **Heavy, saturated blocks.** The water card is deep navy, the invite card deep green, chips
   deep teal. In dark mode they sit next to each other and clash.
4. **Default Roboto** feels technical. A rounded face softens every screen at once.
5. **Large top bar with a big gap** under every title wastes the top fifth of the screen.
6. **Everything is static.** Numbers, lists and screens appear instantly; nothing confirms an action.

### Usability
1. **Add expense shows everything at once:** 10 category chips, paid-by mode, payer chips, 5 split
   chips and people, before you reach Save. Most expenses are "I paid, split equally", so the
   defaults should be one summary line you can open.
2. **The amount isn't the hero** of Add expense; it's an ordinary text field.
3. **Save is only at the bottom** of a long form.
4. **The Voice button wraps** ("Voic / e") at font scale 1.1; three wide buttons don't fit.
5. **"1 members"** grammar on group cards.
6. **The ledger screen leads with zeros:** two Rs 0 tiles and an empty settle-up card come before
   the expenses you came for.
7. **Water needed fires instantly** with no confirmation and no undo; a mis-tap asks two people.
8. **No feedback** after saving, recording a payment or marking a duty done, apart from a snackbar.

## Design direction: "soft and warm"

- **Shape:** cards 24dp, sheets and hero cards 28dp, inputs and chips fully rounded (pill).
- **Surfaces:** filled tonal text fields with no outline; chips without borders; cards separated
  by soft tone, not lines.
- **Colour:** a calmer teal-blue primary, pastel tile tints (sky for water, mint for money, peach
  for alerts), and a softer, slightly warm dark background.
- **Type:** Nunito for everything; numbers in bold.
- **Top bar:** compact title, less space above content.
- **Motion:**
  - screens slide and fade in
  - list items fade up as they appear
  - balances count up to their value
  - cards and buttons squash slightly when pressed
  - the water drop gently bobs
  - backlog bars grow in
  - sections expand smoothly
  - the walkthrough icon floats

## Changes, by screen

| Screen | Change |
|---|---|
| All | Soft theme (shape, colour, type), compact top bar, screen transitions, press feedback |
| Home | Gradient hero balance card with count-up; pastel tiles; "Here's your flat today" |
| Add expense | Big centred amount; category as a scrolling row of icon chips; "Paid by You · split equally between 3" summary that expands; sticky Save bar; attachment buttons as compact chips |
| Ledger | Expenses first after a single compact summary strip |
| Money | Correct plurals; soft cards |
| Water | Confirmation sheet for Water needed; bobbing drop; animated backlog bars |
| Walkthrough | Floating icon, soft background blobs |
