# English Buddy — Free Spoken English & Grammar Coach (Android)

This ZIP already contains the complete, audited Kotlin + Jetpack Compose project **plus an automatic Cloud APK Builder** (`.github/workflows/build-apk.yml`) so you do **not** have to install Android Studio or copy-paste any code files manually.

## Easiest Way to Get Your `.apk` (Zero Installation, 100% Free in Browser)

1. Create a free account (or sign in) at [github.com](https://github.com).
2. Click the **`+`** icon (top-right) -> **New repository**.
   - Name it `EnglishBuddy`
   - Choose **Public** (or Private — GitHub gives 2,000 free build minutes/month on private repos and unlimited on public repos).
   - Check **"Add a README file"** and click **Create repository**.
3. Unzip `EnglishBuddy-Complete-Android-Project.zip` on your computer or phone so you see the contents (`app`, `gradle`, `.github`, `build.gradle.kts`, `settings.gradle.kts`, etc.).
4. Inside your new GitHub repository page, click **Add file** -> **Upload files**.
   - Drag and drop **all** the unzipped folders and files (make sure the `.github` folder is included — if hidden on Mac/Linux, press `Cmd+Shift+.` in Finder or use GitHub Desktop).
   - Click the green **Commit changes** button.
5. Click the **Actions** tab at the top of your GitHub repository.
   - You will see **"Build Free Android APK"** running automatically (takes ~2 to 3 minutes).
6. Once a green checkmark appears, click the completed workflow run, scroll down to **Artifacts**, and click **`EnglishBuddy-Installable-APK`** (or **`EnglishBuddy-Release-APK`**) to download your ready-to-install `.apk`!

## Alternative: 3-Click Build in Android Studio
1. Unzip this package.
2. Open Android Studio -> **Open** -> select the unzipped `EnglishBuddy` folder.
3. Wait for Gradle Sync to finish, then click **Build -> Generate App Bundles or APKs -> Generate APKs**.
