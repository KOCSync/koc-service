# YouTube account linking

Google Web client and YouTube Data API v3 use `youtube.readonly` for ordinary linking. Explicit posting authorization additionally requests `youtube.upload` and `yt-analytics.readonly`; enable YouTube Analytics API in the same Google project and include these scopes in the consent configuration. Existing linked users must grant the additional permissions before publishing. The shared callback is `https://api-ko-sync.io.vn/koc/api/v1/social-accounts/oauth/callback`.

The existing authenticated authorize-url endpoint resolves account ownership and requires real KYC APPROVED. The callback consumes the single-use state, rechecks ownership/KYC, exchanges the code with PKCE S256, reads `channels.list?mine=true` and saves encrypted tokens. Sandbox KYC cannot authorize this flow. The selected channel ID is persisted in `open_id` and as the canonical handle; title/avatar are separate display fields. A partial unique index on YouTube `open_id` prevents multiple KOCs linking the same channel, including concurrent callbacks. Reauthorization cannot change the linked channel. Unlink and link again to intentionally select another channel. Multiple-channel responses are rejected rather than guessed.

Subscriber count, public video count and fetch time are retained. Hidden subscriber count remains null. YouTube does not supply aggregate channel likes/following counts, so these are not fabricated. Subscriber counts may be rounded by YouTube. Existing reverify job refreshes expired access tokens, preserves an omitted refresh token and sets `needs_reauth` on invalid refresh grant. UI offers Xác thực lại. External Google apps in Testing may have seven-day refresh tokens for this scope.

## Configuration

Backend-only keys: `YOUTUBE_CLIENT_ID`, `YOUTUBE_CLIENT_SECRET`, `YOUTUBE_REDIRECT_URI`. Existing `OAUTH_TOKEN_KEY` encrypts database tokens. Do not add any Google secret to Vite, frontend files, GitOps values or source control.

From koc-service, import the downloaded Web client file without printing its contents:

```powershell
.\scripts\Import-YouTubeOAuth.ps1 -ClientJson 'C:\path\client_secret.json'
.\gradlew.bat :apps:bootRun --args='--spring.profiles.active=local'
```

This writes ignored `application-local.properties`. The registered production callback will still return to production; local code cannot receive that callback unless Google is separately configured for a local URI. Do not treat a local import as a production Secret update.

On an operator machine with the intended Kubernetes context selected:

```powershell
.\scripts\Import-YouTubeOAuth.ps1 -ClientJson 'C:\path\client_secret.json' -Target Kubernetes -Restart
```

The script merges only the three YouTube keys into existing `dev-koc-service/koc-secrets` via stdin. It preserves all other keys, does not change KYC settings and does not print credentials. Restart is explicit. Deploy the central database migration before the backend: new changeset registers YouTube when absent, preserves existing administrator settings, and rollback disables the platform while retaining linked accounts.

## Acceptance on deployed environment

1. Complete real KYC, add a YouTube account in the KOC profile, click Xác thực and grant Google consent as an allowed tester/user.
2. Verify callback success, channel title/ID, subscriber count and video count from the authenticated profile. No token may appear in browser responses.
3. Reauthorize the same channel; verify encrypted tokens update. Try another channel; verify rejection without altering the existing record.
4. Test expired/revoked refresh grant: preserve old statistics and expose Xác thực lại. Confirm quota errors do not erase stats or falsely signal missing scope.
5. Owned video query uses `videos.list` and compares `snippet.channelId` with the authenticated channel. Shares are unavailable; no YouTube video-list endpoint or direct upload UI is added by this change.

Reference: https://developers.google.com/identity/protocols/oauth2/web-server and https://developers.google.com/youtube/v3/docs/channels/list
