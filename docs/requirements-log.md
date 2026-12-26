# Requirements log

> **What this file is.** Requirements for this shop were gathered through interviews with the
> client, a fashion designer. Each answer is recorded here with its date and where it went in the
> step-by-step spec ([TZ.md](../TZ.md)). Prices, thresholds and other business figures are left
> out on purpose: in the shop they are set by the designer in the admin panel. The step-by-step
> spec (TZ.md) is in Ukrainian.

Statuses: **Moved to TZ** — the answer is in a TZ step; **Planned for stage N** — taken into
account when the stage is detailed; **Open** — no answer yet.

## Catalogue and sizes

| # | Question | Client's answer | Where reflected / status |
|---|---|---|---|
| 1 | Which languages does the site need? | English and Russian; Latvian is not needed for now (2026-11-27). | Moved to TZ, step 2.1 ✅ |
| 2 | Which standard sizes are there? | S, M, L, XL. Anything larger or smaller is made-to-measure (2026-11-27). A "one size" option is needed too (2026-11-28). | Moved to TZ, step 2.4 |
| 3 | Do larger sizes cost more? | No: there are no large standard sizes, so there is no size surcharge. Variant price = the product's base price (2026-11-27). | Moved to TZ, steps 2.4 and 2.5: no size surcharge |
| 4 | What is a review written for? | For a group of models (the same model in other fabrics), not for a single product. The designer groups the products herself (2026-11-27). | Groups: planned for stage 2 (2.6). Reviews: planned for stage 3 (3.6) |
| 5 | Who counts as a "verified buyer", and how many reviews can one leave? | [unclear: the notes say "bought any product of the group; one review per user per group", but do not say whether this is the client's answer or our proposal] | Open — decide before 3.6 |
| 20 | How is a print or a multicolour fabric shown in the colour picker? | A swatch of its dominant colour is enough, no separate icon (2026-12-26). | Step 2.4: every colour has one swatch value |
| 21 | Are tags or collections needed, where one product can be in several at once ("Summer", "Gifts")? | Yes (2026-12-26). They are separate from the groups of one model in other fabrics, where a product is in one group only. | Planned for stage 2, after the filters (2.9) |

## Made-to-measure

| # | Question | Client's answer | Where reflected / status |
|---|---|---|---|
| 6 | How is a made-to-measure item ordered? | The buyer enters measurements and an email and presses a button. The designer sets the price herself and sends an offer. There will be no price formula based on measurements (2026-11-27). | The product card shows the "from" price: moved to TZ, step 2.3 ✅. Made-to-measure request: planned for stage 3 (3.1–3.2). Payment after the offer: planned for stage 4 |
| 7 | Is there a fixed surcharge for made-to-measure? | No, the designer sets the price by hand each time: by measurements, complexity and so on (2026-11-28). | Moved to TZ, step 2.3 ✅. The surcharge field was kept optional (empty = no surcharge), so a "from" price can be shown later |
| 8 | How many measurements are needed? | A small fixed set of measurements plus a free-text field (wishes) (2026-11-27). | Planned for stage 3 (3.2) |
| 9 | Should measurements be saved in the buyer's profile? | No: they can change within a month, so every order has its own measurements (2026-11-27). | Planned for stage 3 (3.2) |
| 10 | Does a made-to-measure request need a login, or is an email enough? | — | Open — decide when detailing stage 3 |
| 11 | What happens if the buyer does not accept the price or does not pay? Can the manual price be lower than the "from" price? | — | Open — decide when detailing stage 3 |
| 12 | How long are measurements and weight kept (personal data, GDPR)? | — (not discussed yet) | Open — decide before 3.2; the same goes into the Privacy Policy (6.1) |

## Delivery

| # | Question | Client's answer | Where reflected / status |
|---|---|---|---|
| 13 | Which buyer details are needed for delivery? | Postal address, postcode, email, phone (2026-11-27). | Planned for stage 3 (3.2) |
| 14 | Which delivery methods are offered? | Latvijas Pasts and FedEx, paid (2026-11-27). | Planned for stage 3 (3.2). Open: FedEx as a separate method or only for some countries; whether parcel lockers / pickup in Latvia are needed |
| 15 | Is there free delivery? | Yes, from a certain order total (2026-11-27). The designer sets the threshold herself in the admin panel; it is counted from the total of the items in the cart; with no threshold there is no free delivery (2026-11-28). | Planned for stage 3 (3.2) and stage 5 (admin panel). Open: whether the threshold is the same for all countries |
| 16 | How is the delivery price calculated? | It depends on weight, parcel size and country. The client will enter the prices later; they are edited in the admin panel and are not in the code (2026-11-28). | Planned for stage 3 (3.2) and stage 5. Decision (confirmed 2026-11-28): our own rate table (country zone × weight range → price) behind a separate interface, so a carrier API can be plugged in later. Latvijas Pasts has no public rates API (checked 2026-11-28). Where to store product weight (and maybe dimensions) — decide before 3.2 |
| 17 | VAT, customs documents and currency for delivery outside Latvia | — (not discussed yet) | Open — decide before stage 3 |

## Payment and legal

| # | Question | Client's answer | Where reflected / status |
|---|---|---|---|
| 18 | Is the designer a VAT payer? | — (the client will clarify) | Open |

## Technical notes (not from the client)

| # | What | Where reflected / status |
|---|---|---|
| 19 | If two buyers order the last item at the same time, only one can be sold: stock is written off atomically, and the second order gets 409. Made-to-measure items do not write off stock. | Planned for stage 3 (3.2), with a test for parallel checkouts |
