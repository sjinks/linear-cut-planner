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
  appear before the list. From 0.1.3, a compact numbered step control identifies the
  current step and supports direct jumps. Setup and Parts advance with a named
  Next action; Stock calculates and Results can recalculate. Project navigation
  scrolls with the body, leaving more room for input at enlarged text sizes.
- Profiles: save named material/cutting presets separately from inventory; apply
  exact dimensions and add missing standard purchase lengths without copying
  quantities, prices, parts or physical inventory. Profiles are device-local,
  not part of a single-project JSON backup.
- Calculation: clicking Calculate validates inputs; accepted requests navigate
  immediately to Results. Running state displays a progress indicator and
  Cancel. Completion shows the new plan without any scrolling or second click.
  Validation/cancellation feedback is explicit and previous stale results are
  not displayed. Export actions are near the plan summary.
- Accessibility: use native Material components and semantics, meaningful
  section headings, labelled selection and live status announcements. Wrap
  actions instead of assuming a fixed text width. Dedicated API 34+ instrumentation
  enables Android Accessibility Test Framework checks, with no blanket suppression;
  another test runs the sample flow at actual 200% system font scale. Physical
  TalkBack, dark theme, landscape and other screen sizes still require manual review.
  Static contrast calculations for the explicit light/dark text pairs found ratios
  of 6.61:1 or higher for the checked primary, background and surface-variant pairs.
  This does not demonstrate whole-app WCAG conformance.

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
