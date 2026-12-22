# Guild Glory Pro (Keyless TCP Engine)

## Build
Push to GitHub `main` -> Actions builds debug APK automatically.

## Usage
1. Install APK.
2. Enter Guild ID, toggle Auto Join Guild.
3. Generate Accounts -> choose 4/8/16 bots (1/2/4 teams).
4. Start Engine -> bots create guest accounts, connect TCP, join guild/team, and cycle matchmaking.
5. Floating Overlay -> grant overlay permission, tap floating fire button to open live panel.
6. Bots are saved in `bots.json`; after phone restart just open app and press Start Engine again.

## Notes
- No API key required. Auth uses public Garena guest OAuth + TCP protobuf/AES-CBC flow.
- Glory is updated from TCP 0500 packets and public keyless fallback endpoints; no fake increments.
- Game updates may require bumping CLIENT_VERSION / RELEASE_VERSION in GloryConfig.kt.
