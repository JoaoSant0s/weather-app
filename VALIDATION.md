# Migration validation

Validated December 3, 2026, from `D:\Projects\Personals\android\weather-app`.

## Existing project preservation

- Kept application ID/namespace `com.joaosant0s.weatherapp` and root project name `Weather App`.
- Kept the existing Gradle 9.6.0 wrapper, AGP 9.4.1, compile/target SDK 37, min SDK 24, daemon JVM criteria, and Android Studio configuration.
- Integrated the app implementation and seven library modules; Android libraries use AGP's built-in Kotlin support.
- Added Java time desugaring to support the existing Android 7 minimum version.
- Kept the original template unit/instrumentation tests and theme source files. Replaced the template activity and launcher artwork with the weather implementation.
- The original editable files were backed up to ignored `work/pre-migration-original/` before changes. The earlier prototype folder remains available; this project does not load its source, resources, or build scripts.

## Build checks

Command: `gradlew.bat :app:assembleDebug :core:domain:test :app:testDebugUnitTest :app:lintDebug`.

- Debug APK built successfully.
- Domain tests: 4 passed, no failures/errors.
- Existing app unit test: 1 passed, no failures/errors.
- Android lint passed with no errors. Remaining advisories include dependency upgrades, retained unused template resources, and optional code cleanup.
- The instrumentation test APK built successfully using `:app:assembleDebugAndroidTest`.

## Connected device checks

Device: Motorola Moto G100, Android API 31.

- Installed both the app and instrumentation APKs built by the correct project's wrapper.
- AndroidJUnitRunner: **2 device tests passed** — original package identity test and new settings/location navigation test.
- Navigation test verified source settings, comparison-mode controls, location selection screen, and returning to forecast. Automatic mode was restored.
- Launched `com.joaosant0s.weatherapp/.MainActivity` successfully; device UI displayed the weather onboarding screen under the correct app package.

## Validation limits

- Device tests do not exhaustively validate forecast accuracy, offline behavior, or all Android API levels.
- The new app retains the existing project's identity, so it has separate app storage from the earlier `com.atmos.weather` prototype. No private location/cache data was copied between installed apps.
- Live Play Age Signals responses require an eligible Google Play test distribution. A successful sideload/install or compilation does not establish age-assurance eligibility or legal compliance.

## Wind-direction update — December 3, 2026

- Built debug app and instrumentation APKs from this project successfully; Android lint passed with 0 errors (22 existing advisories).
- Unit tests: 9 passed (8 domain, 1 existing app test), no failures/errors.
- Device instrumentation: 3 tests passed on the Moto G100. The new screen test verifies current, hourly, and weekly wind-direction presentation using controlled data.
- Domain tests cover cardinal bearings, 16-point boundaries, 360-degree wrapping, missing/invalid readings, and calm wind.
- Installed and launched the updated app. The real current forecast displayed a compass label and degrees on the wind card.
- Opened a live device mirror for the user; a screenshot of the running app is available in the chat.

## Selected day/hour layout — December 3, 2026

- Final debug application and instrumentation APKs built successfully; lint passed with no errors (22 advisories).
- All 13 unit tests passed: 12 domain tests and the existing app unit test.
- All 3 device instrumentation tests passed on the Moto G100. The selection test changes the day, checks temperature/feels-like updates, changes the selected hour, and returns to Today/Now; source settings and location navigation remain covered.
- Added domain tests for local-midnight cutoffs, future-day availability, repeated DST hours, and weather-code symbol selection.
- Installed and opened the app on the connected device. The live layout displays real current/feels-like temperatures, remaining hourly previews, and daily high/low condition previews.
- A real next-day selection was also checked on the phone and screenshots captured for the chat. Coverage/accuracy and all Android configurations are not exhaustively tested.

## Java 25 migration — December 9, 2026

- Updated Java source/target compatibility, toolchains, and Kotlin JVM targets to 25 in all eight modules. Upgraded Kotlin and the Compose compiler to 2.5.0; Gradle 9.6.0, AGP 9.4.1, SDK levels, and signing were retained.
- Verified compiled classes from every module have class major version 69 (Java 25).
- Debug application and instrumentation APKs built successfully. All 13 unit tests passed. Lint passed with 0 errors and 20 warnings.
- Installed the rebuilt APKs on the Moto G100 and ran all 3 instrumentation tests successfully.
- Aligned Android Studio compiler/language-level metadata to 25. Changes were not staged or committed.

## Weather/settings refinements — December 9, 2026

- Debug app and instrumentation APKs built successfully. All 13 unit tests and 8 device instrumentation tests passed. Lint passed with no errors and 20 warnings.
- New device tests cover combined temperature presentation without duplicate tiles, refresh-button scroll-to-top, pull-to-refresh at the beginning of the list, absence of refresh during ordinary downward scrolling away from the top, and duplicate-request prevention while refreshing.
- Settings tests cover dropdown selection, closing the menu after selecting one method, privacy information hidden until requested, dialog dismissal, and no age request caused by opening information.
- Navigation regression tests verify the removed header is absent and settings/location navigation still works. Day/hour selection regression remains covered.
- Captured and visually inspected day and night partly-cloudy icon fixtures on the Moto G100. Both the celestial body and lower/right smaller cloud are visible without overlapping adjacent text.
- Installed and opened the updated application on the Moto G100 and captured the live weather layout for the chat.
- Confirmed all eight modules still emit Java 25 class files (major 69). No signing or Java configuration was changed for these UI refinements.
