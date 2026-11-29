# Metronoob engineering rules

- Implement only the explicitly requested phase. Use the roadmap for context when working on a phase.
- Add dependencies only when the requested functionality requires them.
- Keep the app completely offline. Do not implement analytics, advertising, networking, or account systems.
- Drive future audio timing from audio frames. UI timers must never schedule beats.
- Treat very low BPM values as first-class use cases. Support manually entered integer tempos from 1 to 300 BPM, including 1 BPM.
- Keep audio logic separate from UI logic.
- Write tests for core functionality as it is introduced.
- Never commit credentials or signing keys.
- Never report an unexecuted test as passed.
- Do not merge into `main` without approval.
