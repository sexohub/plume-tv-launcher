# Wallpapers

This folder is reserved for custom downloadable `.webp` wallpapers hosted in this repository.
The 10 upstream wallpaper pack files were removed. Three default 4K WebP wallpapers ship inside the APK at `app/src/main/res/drawable-nodpi/` (`wall_default.webp`, `wall_aftermath.webp`, and `wall_game_night.webp`).

Plume stores full 4K files and renders still wallpapers at native **3840 × 2160** on supported 4K TVs (`!isLowRamDevice`, `memoryClass >= 192`, excluding `Hisense lushan`), falling back to **1920 × 1080** otherwise or on `OutOfMemoryError`.

## Publish a new wallpaper

1. Add a `.webp` file to this directory on `main`.
2. Use letters, numbers, underscores, or hyphens in the filename. Start with a letter or number.
3. Keep the same filename when you replace an existing wallpaper.
4. Make sure the wallpaper repository constants (`REPO` / `PACK_URL` in `MainActivity.kt` and catalog fetch in `Pickers.kt`) point to this repository.

Names come from filenames. For example, `11_Future_Sunset.webp` appears as **Future Sunset**.
Each file must stay below 50 MB. The current directory API supports fewer than 1,000 entries.
No app catalogue edit, generated index, or app release is needed for later uploads.

## On the TV

Open **Plume settings → Wallpaper → Built-in**. Plume checks the GitHub directory when this screen opens.
It lists new photos and automatically updates photos already downloaded, using GitHub content hashes.
Select a new photo to download and use it. **More photos** downloads all missing photos.

Each download replaces only its own file after size, content hash, and WebP header checks pass.
A failed download keeps the previous file. Unchanged files do not download again.
Plume keeps other downloaded wallpapers, including files no longer listed on GitHub.
Saved selections use filenames, so replacing a file keeps its selection.

If GitHub is unavailable, downloaded wallpapers remain available.
Users need the app version that includes this feature once. Later wallpaper changes need no app update.
