# Daily Ledger (ExpenseTracker)

An offline-first Android expense tracker built with Kotlin and Jetpack Compose (Material 3).

## Features

- **Home, History & Insights** — Track daily income and expenses, browse transaction history, and view spending charts.
- **Budgets & Planned Items** — Manage budgets and upcoming planned expenses.
- **Loans Tracking** — Record and manage loans via a dedicated Loans screen.
- **Payment Notification Parsing** — Reads supported payment notifications (`PaymentNotificationListenerService`) and prompts you to log transactions.
- **Offline Voice Assistant** — Parse and add entries using offline voice commands (`OfflineVoiceEngine`, `VoiceCommandParser`).
- **Daily Reminders** — Scheduled reminder notifications (`DailyReminderScheduler`).
- **Security** — PIN lock screen and biometric authentication support (`androidx.biometric`).
- **Backup & Restore** — Local backup/restore and monthly backup export (`BackupManager`, `MonthlyBackupWriter`).

## Tech Stack

- **Language:** Kotlin 2.2.10
- **UI:** Jetpack Compose, Material 3 (Compose BOM `2026.02.01`)
- **Build:** Android Gradle Plugin `9.5.3`, Java 11
- **SDK:** Min SDK `24`, Compile / Target SDK `37`
- **Storage:** Local SQLite (`ExpenseDatabaseHelper`)

## Project Structure

```text
app/src/main/java/com/example/expensetracker/
├── data/            # SQLite helper, repository, backup & sample data
├── model/           # Data models and expense calculations
├── notifications/   # Payment notification listener, parser & daily reminders
├── security/        # Security utilities
├── voice/           # Offline voice engine and command parser
└── ui/
    ├── components/  # Reusable sheets, charts & UI components
    ├── screens/     # Home, History, Budget, Insights, Loans & PIN lock screens
    └── theme/       # Material 3 colors, typography & theme
```

## Getting Started

1. Open the project in Android Studio.
2. Sync Gradle and let dependencies download.
3. Run the `app` configuration on an emulator or Android device (API 24+).

## Running Unit Tests

```bash
./gradlew test
```

## Development Workflow

- Work and push changes on the `dev` branch.
- Open a Pull Request from `dev` into `main` for review and merge.
