# FamilySearch Review Agent — Android starter

This is a starter source project, not an installed APK or a certified FamilySearch integration.

It is designed for Android 11+. It captures the active screen through Android Accessibility, sends it to a private vision-model backend, and attempts an accessible Match/Edit/Not a person action. The backend returns `stop` when handwriting is uncertain.

## Safety and limitations
- Maximum 20 review decisions per run.
- Conservative thresholds: 0.94 for Match/Edit and 0.97 for Not a person.
- Stops on ambiguity, missing controls, failed network calls, or unsupported dialogs.
- Never expands initials or guesses from family context alone.
- UI automation can break if FamilySearch changes its layout. Test cautiously and verify every result.
- Check FamilySearch's current terms and policies before using automation.
- Historical handwriting recognition is fallible; this is an experimental assistant.

## Setup
1. Deploy `backend/server.py` privately over HTTPS.
2. Set environment variables `OPENAI_API_KEY` and `AGENT_TOKEN`.
3. Set `BACKEND_URL` and `AGENT_TOKEN` in `AgentConfig.kt`.
4. Open the project in Android Studio and build/install it.
5. Enable the app's Accessibility service in Android Settings.
6. Open Get Involved, then tap Start agent in this app.
7. Keep the phone awake and the Get Involved review screen in front.

The app source is a prototype. It may need an app-specific adapter for the exact accessible labels and edit dialog exposed by your installed FamilySearch version.
