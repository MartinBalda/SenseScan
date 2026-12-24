# Accessibility scope

What SenseScan covers today, what it leaves out on purpose, and why. Use it to prioritize work after production and to state the app's limits honestly, for example in the CLAU 2026 talk.

Last updated: 2026-11-10.

## Covered

- **Blind users with TalkBack:** guidance by tones, vibration and voice; results announced as one plain sentence; accessibility headings on every screen and dialog; focus moved to the result.
- **Touch targets and layout:** the primary button is at least 64dp tall and every other control at least 48dp. The home screen has a visible "More options" accessibility heading. Button icons are decorative, so the label carries the meaning. The reading and focus order equals the visual order, including the two-column landscape layout.
- **Deafblind users with a braille display:** every spoken hint is also visible text, so a braille display shows it.
- **Low vision:** larger text option, light and dark themes, selectable result text.
- **Low-end phones:** compatible preview mode, tested on a Moto E22, a POCO C75 and a 1 GB tablet. Results on the tablet are partial.
- **Privacy:** no ads, no accounts, no tracking; product lookup is optional.
- **Languages:** Spanish (neutral tuteo) and English. A German draft is under review by a tester.

## Left out on purpose

| Area | What is missing | Why |
|---|---|---|
| Scan history | Hearing an earlier result again without rescanning it | Design cost: deletion, privacy, how many results to keep. App size is not the issue, because a text list is a few KB. |
| Expiration dates | Typing an expiration date the app did not detect, a list of dates, reminders | Design and testing cost. |
| Easy-to-read and plain language | Texts checked against easy-to-read and plain-language guidelines (for example ISO 24495-1 and the easy-to-read standards) | Needs a review with people who have cognitive disabilities, plus a validation process. |
| Sign language | Help and key messages in Argentine Sign Language (LSA) or other sign languages | Videos would add many MB unless they are streamed. Needs Deaf interpreters and validators. |
| Pictograms | Pictograms (for example ARASAAC) for people with cognitive disabilities or with low literacy | Asset size, a design pass on every screen, and validation with users. |

## Not verified yet

Each of these may already work, but no tester has checked it.

- **Motor disabilities:** using the app with Switch Access and with Voice Access. For Voice Access, a button's accessible name must contain its visible text, so a user can say "tap Copy".
- **Deaf users without a screen reader:** that the guidance tones also have a vibration and a visible equivalent.
- **Low vision with magnification:** using the app with Android Magnification and with the largest font and display size.
- **Older adults and users with little technology experience.**
- **One-handed use, or a phone fixed in a holder,** for example on a wheelchair.
- **WCAG verification pass:** a full pass is still to be done.

## Next step

Several items need people with the matching disability to test them, so they depend on recruiting testers more than on code.
