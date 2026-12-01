# Ticket fixtures

A **Ticket** is read twice (#526): once from the PDF's own text layer and once by OCR.
`parseTicketFields` compares the two readings and picks the artist, the venue and the
date, reconciles the barcodes into **Admissions** (#441), and gives each **Admission** its
seat where the ticket says which is which. It exists twice, in Swift and in Kotlin, and these are the cases both copies must
agree on. Neither platform owns them. This file is the contract: the schema, what each
platform's test does with it, and the rules the cases pin.

## Schema

One file per case:

```json
{
  "about": "what the case is, and which lines are real, placed or reconstructed",
  "readings": [{ "origin": "textLayer", "lines": ["…"] }, { "origin": "ocr", "lines": ["…"] }],
  "barcodes": [{ "symbology": "qr", "payload": "SYNTHETIC-…", "page": 0 }],
  "expected": {
    "artist": { "value": "…", "support": "both" },
    "venue": "unchecked",
    "date": { "value": "dd-MM-yyyy", "support": "ocr" },
    "admissions": [{ "symbology": "qr", "payload": "SYNTHETIC-…", "corroborated": false,
                     "seat": { "section": "B", "row": "5", "seat": "12" } }],
    "skipsPrompt": true
  },
  "knownFailure": { "artist": "why no rule gets this right yet" }
}
```

- **`readings`**: exactly what an extractor hands the parser, one entry per reader
  that produced text, so no PDF is needed. `origin` is `textLayer` or `ocr`. Lines are
  as captured, including a text layer's trailing `\r` (see *Lines*).
- **`barcodes`**: every barcode the evidence carries, in the order found. It may be
  empty. `symbology` is one of `qr`, `code128`, `ean13`, `ean8`, `upca`, `upce`,
  `aztec`, `pdf417`, `datamatrix` (zxing's `QR_CODE` is `qr`, `CODE_128` is `code128`,
  and so on; Vision's `.qr` is `qr`). `payload` is the decoded payload as text, handed
  to the parser as its UTF-8 bytes. `page` is the zero-based page it was found on, and
  0 when absent. Every payload here is synthetic: never a real ticket's payload, and
  never a hash of one.
- **`expected`**: every key is always present.
  - `artist`, `venue`, `date`: `{value, support}`, or `null` when nothing may be
    found, or `"unchecked"` when the case deliberately asserts nothing about it.
    `date` is `dd-MM-yyyy`. `support` is `both` when both readings produced the value,
    otherwise the one origin that did (`textLayer` or `ocr`).
  - `admissions`: every **Admission** the result carries, in order, each as
    `{symbology, payload, corroborated, seat}` (payload as text). `[]` when there are
    none. Never `"unchecked"`: nothing about it depends on a redacted line. `seat` is
    `{section, row, seat}`, `section` `null` when the ticket names none; an entry
    without a `seat` key (or with `null`) expects no seat, which is every case written
    before seats were read.
  - `skipsPrompt`: whether a complete read may be added without asking, or
    `"unchecked"`.
- **`knownFailure`** (optional): a map from a field name (`artist`, `venue`, `date` or
  `skipsPrompt`) to the reason it is expected to fail on both platforms. The expected
  value is still the right answer.

### What each platform's test does

- Assert every field that has a value, including `null`. For `artist`, `venue` and
  `date` that means both the value and its support.
- `"unchecked"`: assert nothing about that field. It is used only where the answer
  depends on text nobody has seen: a line the probe redacted, or a placement that was
  reconstructed. Asserting it would pin the redaction rather than the rule.
- `knownFailure`: run that field's assertions as an expected failure, and strictly. The
  test fails if the field starts reading right, so the flag gets removed together with
  the fix. iOS wraps just that field's assertions in `XCTExpectFailure`'s block form. A
  platform without strict xfail asserts that the field is *not* the expected value.
  Every other field of the case is asserted as usual.
- `admissions` is asserted in full: the same count, and each entry's symbology,
  payload, corroboration and seat, in order.
- Read every `*.json` in the folder, fail if there are fewer than 34 (raise the floor
  with the corpus), and print how many ran.

## Lines

Before any rule runs, each line is **tidied**. Runs of whitespace, including `\r` and
`\n`, collapse to one space. Then any of ` \t.,;-–—|·•` is trimmed off either end. A
colon is kept, because `Artist:` on its own line is a label. Lines that are empty after
tidying are dropped.

**Redaction marker.** `████` is a line the probe redacted. It has no letters and no
digits, so no rule can use it, and it keeps the real line count and positions. Both
parsers treat it like any other line, which in practice means ignoring it.

**Folding**, used wherever two lines are compared: lowercase, then keep only letters
and digits. `Rockefeller,Oslo` and `Rockefeller, Oslo` fold to the same key.

## The rules

### One reading on its own

1. **The date.** Every line that reads as a date is a date line, and no date line is
   ever a name. The night is **the first date line down the reading that is not a
   purchase date**. A purchase date is used only when the reading has no other date.
   - A **purchase date** is a date on a line containing one of `kjøp`, `bestil`,
     `ordre`, `order`, `purchase`, `booked`, `booking` (lowercased, matched inside
     words, so `Kjøpsdato`, `Ordered` and `Order date` count). It is also the value on
     the line under a label that ends in `:` and contains one of those words
     (`Kjøpsdato:`, then `01.05.2025`).
   - Why: the probe's Eventim text layer prints its order block above the event, so
     "first date down the page" took the purchase date (01-05-2025) instead of the
     night. A label is the generic tell, whatever the vendor. A purchase date is passed
     over but not thrown away, because with nothing else it is still the best-known
     date, and the person reviews the read anyway. Nothing prefers a date with a time
     of day: no case needs it, so it is not a rule.
2. **A labelled field**: `Artist: …` / `Venue: …` (labels `artist`, `artists`, `act`,
   `performer`, `performing`, `headliner` / `venue`, `location`, `place`, `where`,
   `hall`). The value can also be on the next line when the label stands alone. A label
   line is never guessed as anything else. The first match wins.
3. **`X at Y`** / `X live at Y` / `X @ Y`, on a line that is not a date line.
4. **Guessing**, for whatever is still missing. Only **guessable** lines are
   candidates. A guessable line:
   - has at least 2 letters and at most 80 characters
   - has no digit (a code, price, address or door time)
   - has no `/` (a seating category, `STÅPLASS/STANDING`)
   - doesn't end in `:`, `!` or `?` (a heading, or an ad's tagline)
   - is not a **ticket banner**: a caps line whose folded text contains `ticket`,
     `billett` or `biljett` (`TICKETLINE`, `BILLETTSERVICE`, `E-TICKET`). See below.
   - is not a **seat line** (`Seksjon: Parkett venstre`, `SEKSJON RAD SETE`). See *The seat*.

   A **caps line** is a guessable line where at least 4 in 5 letters are uppercase.
   - **Around the date:** when the reading has no caps line, and there is a guessable
     line both above and below the night's date line, the nearest guessable line above
     it is the artist and the nearest guessable line below it is the venue. Lines in
     between that aren't guessable are skipped. This is the "caps guard also applies to
     the lines around the date" in the spec, and Android's current neighbour check
     (non-blank, no trailing `:`) has to become this guard.
   - **Otherwise:** the caps lines in reading order, then the other guessable lines in
     reading order. The first is the artist and the second is the venue.

**The banner guard, and why it is a word.** The probe found `TICKETLINE` in the text
layer as well as in OCR, at line 0 of both, with `MORK WATER` two lines below. So
agreement between the readings can't keep it out. Its position can't either, because
readings have no page boundaries and a second page's masthead lands mid-reading. What
tells it apart is that it names the ticket. The words are the ticket's own vocabulary
in the app's languages, not a list of vendors (#441 keeps vendor lists out of scope).
Only caps lines are asked, so `The Ticketmen` in ordinary case is still a name.

### Two readings

Each reading gets candidates by the rules above. The text layer is guessed from all its
lines. OCR is guessed first from only the lines the text layer also has (by folded
key). Only for a field that leaves empty is OCR guessed again from all its lines, and
that second pass may not give one line both names. An OCR-only line is usually a
picture, such as a logo, so it may fill a field only when nothing the text layer also
shows could.

Then per field:
1. If the two candidates fold equal, the text layer's spelling wins, with support `both`.
2. If the text layer's candidate appears in some OCR line (folded, as a substring), it
   wins, with support `textLayer`.
3. If OCR's candidate appears in some text-layer line, it wins, with support `ocr`.
4. Otherwise, for names, the one with more letters wins with its own single support,
   and a tie goes to the text layer. For the date, the text layer's wins.

For the date, "equal" means the same day, and "appears" means that some line of the
other reading reads as that day. When only one reading has a candidate, that candidate
wins with its origin's support.

### The Admissions

The evidence carries **every** barcode (`barcodes`); the result carries its **Admissions**
(#441), reconciled from them:

1. **What can be one.** A barcode with a symbology and a non-empty payload. Anything else
   is not something a door can be shown.
2. **Linear codes only when no 2D code was found.** When the ticket's barcodes include
   any 2D code (`qr`, `aztec`, `pdf417`, `datamatrix`), on any page, only the 2D codes
   can be Admissions: a linear code beside one is an order or reference number. The two
   extractors see different evidence here: iOS's Vision reports every symbology on a
   page, and Android's zxing pass looks for more of the first code's own format. Putting
   the rule in the parse is what makes a page with a QR and an order-number Code 128 one
   Admission on both (`admission-rule-linear-beside-a-qr`).
   **Retail formats only when alone.** Among linear codes, `ean13`, `ean8`, `upca` and
   `upce` are dropped when anything else was found, and kept when they are all there
   is. Real tickets showed EAN and UPC hits beside the QR that is the Admission (the
   Android probe, #441): unverified, possibly other print, possibly false positives.
   **Provisional**, both halves: a default until a real ticket says otherwise, not a
   finding.
3. **In page order**, and within a page in the order found.
4. **One per payload**, the first kept. The same payload on three pages is one
   **Admission**; the same payload in two symbologies keeps the first one's.
5. **Corroborated** when the payload, read as strict UTF-8 with space, tab, `\n`, `\r`
   and `*` taken out, appears inside some line of some reading with the same taken out
   (`*TESTQRAA1*` corroborates `TESTQRAA1`). Exactly those five, spelled out on both
   twins: Kotlin's `isWhitespace` and Swift's `whitespacesAndNewlines` disagree about
   U+001C–001F, and a GS1 payload's GS (FNC1) is U+001D
   (`admission-rule-corroboration-keeps-gs`). Every reading's raw lines count, before tidying. A payload
   that is not valid UTF-8 is never corroborated. Corroboration is evidence recorded on
   the **Admission**, never a filter: an uncorroborated one is kept and shown.

Nothing here prefers a QR over another 2D code, and a Code 128 on a ticket with no 2D
code is an **Admission** like any other. Whether the
app can redraw one is not the parse's business either: each app redraws every
**Admission** and reads it back at import (`checkedForRedraw`, #441 story 29), and
routing will not act without the person on a ticket with one that did not read back.
That check is not in this corpus, because what can be redrawn differs by platform
(CoreImage has no Data Matrix generator); `skipsPrompt` stays a property of the read.

### The seat

Each reading's seats are read from its tidied lines, then given to the **Admissions**:

1. **Words.** A line's words are its text with each `:` made a space, split on spaces,
   each tidied as a line is, empty ones dropped. A **seat word** is one of these, matched
   whole and lowercased:
   - section: `section`, `seksjon`, `sektion`, `sektor`, `sector`, `block`, `blokk`,
     `tribune`, `tribun`
   - row: `row`, `rad`, `rekke`, `reihe`
   - seat: `seat`, `sete`, `plass`, `plats`, `platz`, `sitzplatz`

   `STÅPLASS/STANDING` is one word and not a seat word.
2. **A line's parts.** Each seat word takes the words after it, up to the next seat
   word, as its value, where they read as one; words before the first seat word are
   passed over (`Entrance B Section 101 Row F Seat 12`). A row or a seat is exactly one
   word of at most 4 letters and digits (Unicode alphanumerics, counted in scalars) with
   a digit in it, or of at most 2 letters (`12`, `F`, `AA`, `112B`). A section is 1 to
   3 words, at most 24 scalars, with a letter or digit in it (`Parkett venstre`). So
   `Velg din plass i salen` names nothing.
3. **A table.** A line of nothing but seat words (`SEKSJON RAD SETE`, or `Rad:` alone)
   with, on the next line, as many words, none a seat word, each a valid value for the
   word above it, names those parts and uses both lines.
4. **Runs.** A **seat line** is a line that names a part, or a table's header. A seat is
   read from one run of consecutive lines that name parts. Within a run, a part named a
   second time starts the next seat. Any line that names nothing ends the run. A seat
   is kept when it has a row and a seat, with its section if the run named one, and
   once: the same seat again is not a second seat. So `OLAF RYES PLASS 11` on its own is
   a seat with no row, and no seat.
5. **Two readings.** The text layer's seats, when it has any; otherwise OCR's. OCR reads
   a small row number as readily wrong as right, and the text layer is the ticket's own.
6. **Which Admission.** When there are as many seats as **Admissions**, they are paired
   in order: the **Admissions** in page order, the seats in reading order, which for a
   ticket of one page per person is the same. Any other count gives no **Admission** a
   seat. A seat the app cannot pin to one barcode is not guessed.

A seat is never part of `isComplete` or `skipsPrompt`: a standing ticket is as complete
as a seated one.

### Completeness and the prompt

- `isComplete`: at least one **Admission**, and the artist, venue and date all present.
  Since #441 a ticket whose only codes are Code 128 (Eventim) can be complete.
- `skipsPrompt`: complete, and either the source had one reading or every field has
  `both` support.

## The cases, and what is real

"Real" means device output, verbatim apart from redaction. "Placed" means real text put
back at a position the probe had redacted. "Reconstructed" means written by us. Each
case's `about` says which lines are which.

| Case | Readings |
|---|---|
| `dayof2-*` | The text layer is the one recorded in #526. The Vision and ML Kit readings are **reconstructed** (no PDF in the repo, and no iPhone probe yet). The garbled text layer is reconstructed. |
| `ticketline-*` | **Real** Pixel readings of `phone-future` (the Gig `f9c51210`), from the Android probe (2026-09-25). Redacted lines are the marker. The venue is `unchecked` because the probe couldn't confirm it, and `skipsPrompt` is `unchecked` because it depends on the venue. |
| `skambankt-billettservice-ocr-only` | **Real** ML Kit lines, page 1 of `real-eticket-2`. The probe's own lines are 11, 15, 17, 19, 25, 27 and 62. The rest of lines 0–25 are **placed** from the real ML Kit blocks in Android's `TicketParsingTest`, which match the probe's skeleton one to one. The buyer name and numbers are made up. |
| `skambankt-billettservice-text-layer-and-ocr` | **Real** text-layer skeleton: only `PARKTEATRET SCENE` survived redaction, and `SKAMBANKT` isn't a text-layer line at all. The date line is reconstructed. Only the date is asserted. |
| `dumdumboys-eventim-ocr-only` | **Real** ML Kit blocks from Android's `TicketParsingTest`. Personal data and the printed barcode number are made up. The artist is the whole event line, and the prompt is shown (see *The artist line*). |
| `dumdumboys-eventim-text-layer-and-ocr` | **Real** text-layer skeleton of `real-eventim-2` (3 real lines). The purchase-date line, the date, the venue and the address are **reconstructed**. It pins the date rule. The artist is the whole event line, the prompt is shown, and the venue is `unchecked`. |
| `ocs-*` | **Real** Pixel readings of PDFs the probe generated (Ocean Colour Scene, not valid for admission). `ocs-flattened-ocr-only` is the OCR-only twin of every `ocs-*` case. `ocs-artist-image` finds no artist (see *The artist line*). |
| `date-rule-*`, `guard-around-the-date`, `admission-rule-*`, `admissions-*`, `seat-rule-*` | **Synthetic**, written by hand to pin one rule each. `admissions-three-on-three-pages` and `admissions-code128-pair-printed` take the shapes of the probe's Billettservice and Eventim tickets, with made-up payloads. |

Replace a reconstructed or redacted reading with a captured one whenever the real PDF
turns up, and drop `unchecked` and `knownFailure` as the evidence allows. The broader
corpus of real tickets matched against setlist.fm is #531; this is its parser-level
subset.

## The artist line

Decided 2026-09-27 (#526):

- **An artist drawn as a picture** (`ocs-artist-image`). When the text layer has no
  artist, the app does not take one from a line only OCR has. That line is a picture,
  and a picture is a logo as often as a name. The artist stays empty, and the person
  types it in the prompt.
- **A date at the top of the page.** When no guessable line sits above the date, the
  line under it is the venue, and there is no artist. The lines further down are not
  guessed as the artist: they are a disclaimer, or the venue again.
- **An artist line with a tour name** (Dumdumboys: `Dumdumboys – XL [romertallførti]`).
  The whole line is the artist. A complete read never skips the prompt when the artist
  has a bracket or a spaced dash in it, so the person cuts it down before it is added.

## Decisions left open

- **The retail rule and the 2D rule** (*The Admissions*, rule 2) are provisional. A
  real ticket whose Admission is an EAN or a Code 128 beside a QR that isn't would be
  read wrong by them.
- **The seat words and value shapes** (*The seat*) are synthetic: no real seated ticket
  is in the corpus yet. The first one that turns up should become a case, and may move
  the vocabulary or the value limits.
