# PixelBlur (LSPosed Module)

Lightweight LSPosed module that uses Android's native SurfaceFlinger window blur (`Window.setBackgroundBlurRadius`, `FLAG_BLUR_BEHIND`, and `BackgroundBlurDrawable`) instead of heavy AGSL shaders—giving you smooth, Pixel-style frosted blur on:

1. **Volume Panel & Expanded Volume Dialog**
2. **Lock Screen Notifications** (slightly translucent ~70% opacity + native background blur)
3. **Package Installer Dialogs**

## How to Build the APK
This zip contains the full Android/Gradle source project (no Android SDK is installed in the chat sandbox to pre-compile it).

### Option A: Build with GitHub Actions (No PC needed)
1. Create a new GitHub repository and upload the contents of this zip.
2. Go to the **Actions** tab → **Build PixelBlur APK** → **Run workflow** (or it runs automatically on push).
3. Download **PixelBlur-APK** from the workflow Artifacts and install `app-debug.apk`.

### Option B: Build Locally
```sh
gradle assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

## Setup in LSPosed / Vector
1. Install the APK and enable **PixelBlur** in LSPosed / Vector.
2. In Scope, select:
   - **System UI** (`com.android.systemui`)
   - **Package installer** (`com.android.packageinstaller` / `com.google.android.packageinstaller`)
3. Reboot (or restart System UI).
