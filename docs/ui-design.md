# UI design and localization

## Direction

A professional workshop utility: neutral steel-like surfaces, a high-contrast
teal primary action, a warm remainder accent, and Material 3 typography.
Avoid decorative chrome; make data entry, exact dimensions and plan feedback
the visual priorities.

- Home: a meaningful empty state with a schematic cut bar, one primary action,
  secondary sample/restore actions and a clearly labelled saved-project list.
- Editor: project details, measurement/currency, material groups, cutting
  settings and optimization are distinct surfaces. Setup, Parts, Stock and
  Results have explicit selection state. Parts/stock add and import actions
  appear before the list. The calculate action remains visible across sections.
- Calculation: clicking Calculate validates inputs; accepted requests navigate
  immediately to Results. Running state displays a progress indicator and
  Cancel. Completion shows the new plan without any scrolling or second click.
  Validation/cancellation feedback is explicit and previous stale results are
  not displayed. Export actions are near the plan summary.
- Accessibility: use native Material components and semantics, meaningful
  section headings, labelled selection and live status announcements. Wrap
  actions instead of assuming a fixed text width. Verify dark theme, 200%
  system font size, TalkBack, and landscape on a real device.

## Localization

English and Ukrainian resource sets include plurals, default project/group names,
and report text. Android 13+ per-app language settings are declared. Existing
user-entered names are not translated. CSV import explicitly selects column and
decimal separators; reject the alternate punctuation in a numeric field rather
than guessing what a value means. CSV exports remain a locale-independent
machine-readable interchange format. Exact solver diagnostics not yet mapped
to resource identifiers can still appear in English.

## References evaluated

- [android-mobile-frontend-design](https://www.skills.sh/krutikjain/android-agent-skills/android-mobile-frontend-design):
  hierarchy, spacing, navigation and text overflow.
- [android-material3-design-system](https://www.skills.sh/krutikjain/android-agent-skills/android-material3-design-system):
  consistent Compose color roles and components.
- [android-compose-accessibility](https://www.skills.sh/krutikjain/android-agent-skills/android-compose-accessibility):
  semantics, selected state, status announcements and typography stress tests.
- [mobile-android-design](https://www.skills.sh/wshobson/agents/mobile-android-design):
  native Material 3 layout and state patterns.

These published references informed the design. No third-party skills or scripts
were installed. The project uses its existing Compose dependencies.
