# Weather App — modular Android weather prototype

Kotlin, Jetpack Compose, direct HTTPS APIs, and eight Gradle modules. No backend, account, or API key is required for the implemented weather sources. This is a noncommercial prototype; check provider licensing before public/commercial deployment.

## Build and run

Open this directory in Android Studio. The existing project toolchain is preserved: AGP 9.4.1, Gradle 9.6.0, compile/target SDK 37, and minimum SDK 24. Gradle uses Java 25 daemon criteria. All eight modules use Java 25 compiler toolchains, Java 25 source/target compatibility, and Kotlin JVM target 25. Kotlin and the Compose compiler use version 2.5.0. Java time desugaring preserves support for Android 7.0/API 24.

```powershell
.\gradlew.bat :app:assembleDebug :core:domain:test :app:lintDebug
.\gradlew.bat :app:installDebug
adb shell am start -n com.joaosant0s.weatherapp/.MainActivity
```

`local.properties` contains the machine-specific SDK directory and is ignored by Git. Dependency versions are centralized in `gradle/libs.versions.toml`. The wrapper and dependency versions are pinned deliberately; newer versions may be offered by Android Studio.

## Modules

| Module | Responsibility |
| --- | --- |
| `:app` | Existing app identity (`com.joaosant0s.weatherapp`), composition root, navigation, lifecycle, ViewModel orchestration, location permission |
| `:core:domain` | Android-free measurements, forecast models, repository contracts, source policies |
| `:core:data` | Open-Meteo networking, response normalization, private disk cache, preferences |
| `:core:ui` | Shared Material theme |
| `:feature:weather` | Current, hourly, weekly, comparison, and measurement details |
| `:feature:location` | GPS/address selection UI |
| `:feature:settings` | Model selection, fallback, UV, hourly intervals, age/privacy UI |
| `:ageassurance` | Google Play Age Signals SDK adapter and transient age state |

Domain never depends on Android or provider response objects. Feature modules use domain models. App wires concrete implementations explicitly; there is no DI framework in this prototype.

## Implemented behavior

- GPS with foreground approximate permission, or city/postal/address search. Street address resolution uses the device geocoder when available; Open-Meteo/GeoNames supplies city and postal-code search. Confirm a result before loading.
- Current temperature, wind, precipitation, relative humidity, US AQI and PM2.5; hourly weather/air data and seven daily weather forecasts. UV daily maxima can be enabled.
- Automatic best-match weather model, pinned NOAA GFS/ECMWF IFS, or comparison against best match. Fallback from a pinned model is optional and labeled.
- Weather and air quality requests run independently; successful sections remain available if another fails.
- Private, location/model-specific JSON disk cache preserving original fetch timestamps. Small settings use SharedPreferences. Room/DataStore are possible next steps, not dependencies of this prototype.
- Bounded network/server retries with exponential backoff and jitter. Numeric Retry-After deadlines are respected; long deadlines stop automatic retries. Manual retry remains available.
- Foreground refresh every 15 minutes while viewing the forecast, paused when the activity is stopped. No background tracking.
- Adaptive Weather Focus icon, themed monochrome layer, light/dark theme.

## Interpretation and limits

Models are accessed through **one weather API operator** (Open-Meteo); model comparison is not a comparison between independent API vendors. CAMS air quality is a separate dataset delivered through Open-Meteo. OpenWeather/OpenAQ adapters are not implemented and would require their own credentials/coverage handling.

Current values are modeled estimates. The app shows valid times, fetch times, and source/model identity. Rain accumulation is distinct from rain probability. Daily precipitation probability is the maximum hourly probability supplied by the API. The three-hour display samples hourly rows; it does not sum them.

Air quality horizons vary. Daily summaries are maxima of available hourly US AQI values, not a newly calculated regulatory daily AQI. Missing future hours/days remain unavailable. Metric identifiers, units, and aggregation definitions are in `Metrics`; additional measurements must also be mapped by the provider and given appropriate presentation.

## Age assurance

The `:ageassurance` module integrates Play Age Signals 0.0.6. Settings → Privacy & age settings explicitly starts the Play flow. Applicable features, SHARED, NOT_SHARED, VERIFICATION_REQUIRED, and technical failure are distinct states. Google Play handles sharing/verification; the app never interprets missing bounds as adulthood. Weather GPS/search locations do not determine age-law applicability.

Age state is held in memory and never sent to forecast providers, analytics, or advertising. No age-restricted feature exists in this prototype. Production experience policies, significant-change approval enforcement, revocation handling, and distribution-specific compliance review remain release work.

**Sideload limitation:** a debug APK installed by ADB may be ineligible for live Play signals. Use an eligible Google Play test distribution to validate real sharing and supervision flows. An unavailable result on a sideload is not evidence that the Play integration succeeds in production.

Official references:
- https://open-meteo.com/en/docs
- https://open-meteo.com/en/docs/air-quality-api
- https://open-meteo.com/en/docs/geocoding-api
- https://developer.android.com/google/play/age-signals/use-age-signals-api
- https://developer.android.com/google/play/age-signals/request-age-signals

## Validation

Domain tests verify source pinning, automatic selection, transient/permanent HTTP classifications, and separation of precipitation amount/probability. Build and lint validate Android modules. Device checks and their results are recorded in `VALIDATION.md`.

## Migration into the existing project

This project is self-contained at D:\Projects\Personals\android\weather-app. No files or runtime resources are loaded from the earlier prototype directory. Existing application ID, project name, Android Studio configuration, Gradle wrapper, SDK levels, and template tests were retained. The app implementation and seven library modules were integrated into that project, adapting to AGP built-in Kotlin.

Original project files were backed up before editing to the ignored work/pre-migration-original directory. Generated build outputs and IDE/cache directories were not migrated.

## Wind direction

The current wind card and hourly rows show a 16-point compass label plus bearing in degrees. Bearings describe where the wind comes from, clockwise from north. The weekly forecast labels the provider's dominant daily direction separately from maximum daily speed; those values need not occur at the same time.

Current/hourly data uses wind_direction_10m; daily data uses wind_direction_10m_dominant. Calm wind displays no meaningful direction. Missing/invalid bearings are unavailable, including older caches without the new property. Null bearings are never converted to north.

## Selectable day and hour timelines

The forecast screen uses a single shared selected day/hour. The hero shows current temperature and feels-like temperature for Today/Now; choosing a day opens its forecast panel and selecting an hourly preview updates all hourly measurements. The selected hour is scrolled into view automatically. Daily cards show condition symbols and high/low temperatures.

Today's hourly strip ends at the next local midnight and omits past hours. Future dates expose all available hours for that local day. Time boundaries use the forecast location's time zone, including daylight-saving transitions. Per-metric subtitles identify the provider/model; tapping a metric reveals its valid and fetch times. Wind arrows point in the travel direction. Weather symbols use provider WMO codes plus daylight state, rather than guessing conditions from rain probability. A collapsible day summary preserves daily precipitation, wind, humidity, and available-air-quality summaries.

New provider fields: apparent_temperature, weather_code, and is_day for current/hourly samples; daily weather_code for daily preview symbols. Older cache files remain readable and unsupported measurements are shown as unavailable.

## Java 25 configuration

Updated December 9, 2026. Java 25 is configured in the Gradle module build files and reflected in Android Studio metadata. Run Sync Project with Gradle Files after opening the updated project. Generated class files have major version 69 (Java 25); the Android build then converts them to DEX. Android API availability remains governed by compileSdk/minSdk and supported desugaring APIs.

## Weather and settings UI refinements

Updated December 9, 2026:
- Temperature and feels-like temperature share one cell and source attribution; their duplicate tiles were removed from the lower metric grid. Each reading still opens its own source/time detail.
- Manual refresh animates the weather list back to its beginning while retaining the selected day/hour. Pull down at the top to refresh; ordinary scrolling farther down does not trigger refresh. Refresh actions are guarded while a request is active.
- The static ATMOS / Weather in focus top bar was removed, retaining safe system-bar insets and the existing bottom navigation.
- Partly cloudy icons place a smaller cloud below/right of the sun or moon; drawing is clipped to each icon's own bounds.
- Selection method is a single-choice dropdown. Privacy/age explanations and full status details are available through the accessible information button. Current status and required Google Play actions remain directly visible.
