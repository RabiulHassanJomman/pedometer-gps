# Pedometer GPS: changes to j4velin/Pedometer (Apache 2.0)

- GPS tracking is on by default; its switch moved to Settings
- GPS positions only count with steps, or at vehicle speed, so drift draws nothing
- Removed the map button on the home screen: the Map tab updates live

- GPS tracking (menu > GPS tracking): walking distance, separate vehicle distance, 7 day view
- Vehicle detection from GPS speed and steps; vehicle bumps are taken out of the step count
- Learns your stride from 200 m stretches with a good signal
- Profile (height, weight, age, sex) and calorie estimate, redesigned home screen
- Live map of walking and vehicle routes on OpenStreetMap (Leaflet 1.9.4 in assets)
- Bottom bar with Home, Journal, Map and Profile
- The journal lists vehicle rides too. A long press on a walk or ride, or the bin on its screen,
  removes it (with undo) or turns it into the other kind; such corrections teach the vehicle
  detection the user's own speed and steps-per-distance limits
- The route records the step counter, so walks recorded from now on show counted steps
- Walks journal: GPS walks of the last 30 days grouped by day, named by time of day; each walk
  has its own screen with moving and total time, estimated steps, energy, pace and speed over time
- Home screen of cards: today's energy, distance and vehicle distance; daily goal over the last
  7 days; the last walk (tap to see it on the map); steps, distance, energy, walking speed and
  vehicle distance with a bar per day, and 7 or 30 days in detail
- Walking speed counts only the time spent moving, and leaves out the start of vehicle rides
- GPS drift while the phone lies still is no walk: walks must get somewhere for at least half
  their distance, and route points without a step since the last one are not saved on foot
- Without steps, GPS movement counts (as a ride) only when the GPS measures a speed of at least
  0.8 m/s twice in a row, so drift no longer adds vehicle distance or starts a ride; a few steps
  now and then (shifting on a chair) are no walk
- The map shows routes as heat lines: the more trips over a road, the darker its colour (amber to
  dark red on foot, sky blue to navy by vehicle); trips along the same road share one line, and
  the dot of where you are stays above the routes
- The map shows only walks, rides and the last 5 minutes: drift and deleted sessions leave it
- Calories include digestion; GPS tracking that was on resumes after an update or a reboot
- New app id `de.j4velin.pedometer.gps`, installs next to the original

## Build the APK without a computer setup
1. Create an empty repository on GitHub and push this folder to it.
2. Open the Actions tab, wait for "Build APK", download `pedometer-gps-apk` and install it.

Or open the folder in Android Studio and run the `fdroidDebug` variant.
