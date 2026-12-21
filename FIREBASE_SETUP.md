# Turning on Google sign-in

First, set your admin address (none of these are committed):
- Android: add `ADMIN_EMAIL=you@example.com` to `local.properties`.
- iOS: create `LunchBuddy/Admin.plist` with a string key `email` holding the address.
- Database: copy `firestore.rules.example` to `firestore.rules` and put the address in it.

1. Go to https://console.firebase.google.com and create a project called LunchBuddy (Analytics is not needed).
2. Build > Authentication > Get started > Sign-in method > Google > Enable > Save. Also enable Email/Password.
3. Project settings > Add app > Android.
   - Package name: com.obliprabu.lunchbuddy
   - SHA-1 (this Mac's debug key): 28:C6:C7:24:2B:3C:77:48:F0:3B:C7:7B:B5:38:0E:C9:53:D3:95:10
   - Download google-services.json into the Android project's app/ folder.
4. Project settings > Add app > Apple.
   - Bundle ID: com.obliprabu.lunchbuddy
   - Download GoogleService-Info.plist into the iOS project's LunchBuddy/ folder.
5. In the iOS project.yml, set GOOGLE_REVERSED_CLIENT_ID to the REVERSED_CLIENT_ID value from that plist,
   then run: xcodegen generate

Do steps 2 before downloading the files, or they will be missing the Google sign-in keys.

Before publishing:
- A release build (and Google Play) has a different key: add its SHA-1 in Firebase too.
- Apple's review rules expect a second option such as Sign in with Apple when an app offers Google sign-in.
- A sign-in app needs a privacy policy and a way to delete the account. Neither is built yet.

## Admin dashboard and feedback

1. Build > Firestore Database > Create database > pick a location near you > Start in **production mode**.
2. Open the Rules tab, replace everything with the contents of `firestore.rules` (next to this file) and press Publish.

Stored online: each signed-in account's email, join date and last use, plus any feedback it sends.
Signed-in families' kids (names, diets, allergies, favorites), week plan and shopping list are also saved in
`profiles/{uid}`, readable only by that account. Without an account they stay on the device. This is information
about children: a privacy policy must say so, and users need a way to delete it, before publishing.
