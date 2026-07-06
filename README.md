# Budget Companion

A **100% on-device**, **free**, **account-less** Android budgeting app. Track your spending by
importing your own bank statement extracts — nothing ever leaves your phone.

> **Your money data never leaves your phone. No account. No subscription. Free.**

## Why

Mainstream budgeting apps are cloud-based, subscription-gated, and require handing your financial
data to a third party. Budget Companion takes the opposite stance: your data lives only on your
device, encrypted, with no backend to host it and no account to create.

## Features

- **Import from bank statement extracts** — CSV first (per-bank column mapping the app remembers),
  with a configurable mapper for any bank plus seeded profiles for common French / EU banks.
- **Local profiles** — multiple users per device, each PIN/biometric-protected and
  cryptographically isolated.
- **Auto-categorization** — rule-based, learning from your corrections.
- **Inter-account transfer detection** — transfers between your own accounts aren't counted as
  spending or income.
- **Necessary vs. unnecessary** spending breakdown.
- **Monthly & annual views** with per-category and per-account graphs.
- **Encrypted export/import** — the backend-free way to back up and restore a profile.

## Tech stack

- Kotlin + Jetpack Compose (native Android)
- MVVM + repository layer
- Room (SQLite), encrypted at rest with SQLCipher
- AndroidX Biometric + Android Keystore; Argon2id key derivation
- Vico for Compose-native charts

Targets Android 12+ (minSdk 31), single-currency EUR for v1. Europe-focused.

## Status

Early development. See the phased roadmap: core ledger → categorization → transfer detection →
views & graphs → security & profiles → encrypted backup.

## License

[MIT](LICENSE)
