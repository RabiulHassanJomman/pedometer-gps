# Pedometer GPS: changes to j4velin/Pedometer (Apache 2.0)

- GPS tracking (menu > GPS tracking): walking distance, separate vehicle distance, 7 day view
- Vehicle detection from GPS speed and steps; vehicle bumps are taken out of the step count
- Learns your stride from 200 m stretches with a good signal
- Profile (height, weight, age, sex) and calorie estimate, redesigned home screen
- Heatmap of walking and vehicle routes on OpenStreetMap (Leaflet 1.9.4 and leaflet.heat 0.2.0 in assets)
- New app id `de.j4velin.pedometer.gps`, installs next to the original

## Build the APK without a computer setup
1. Create an empty repository on GitHub and push this folder to it.
2. Open the Actions tab, wait for "Build APK", download `pedometer-gps-apk` and install it.

Or open the folder in Android Studio and run the `fdroidDebug` variant.
