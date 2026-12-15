ITLOG Offline — Correct Dashboard Period Comparisons

Repository: https://github.com/itcoolstuff/ITLOG_Offline
Branch: "main"

Make a targeted correction to the dashboard period comparison calculations introduced in the latest update.

Do not redesign the dashboard, rewrite the analytics architecture, or modify unrelated features.

1. Week-to-date comparison

Currently, the dashboard compares the entire current Monday–Saturday week against the entire previous Monday–Saturday week.

Change this behavior:

- Determine the current day within the Monday–Saturday reporting week.
- Compare the current week from Monday through today against the equivalent elapsed days of the previous week.
- Example: if today is Wednesday, compare Monday–Wednesday this week against Monday–Wednesday last week.
- Preserve the existing Monday–Saturday reporting convention.
- Handle Sunday consistently with the application's existing week-boundary rules.

2. Month-to-date comparison

Currently, the dashboard compares the entire current calendar month against the entire previous calendar month.

Change this behavior:

- Compare the first day of the current month through today against the equivalent elapsed period of the previous month.
- Example: if today is the 15th, compare the 1st–15th of this month against the 1st–15th of the previous month.
- Handle shorter previous months safely.
- Example: when comparing March 31 against February, use February 28 or 29 as the previous period's final date.
- Never create invalid calendar dates.

3. Apply consistent calculations

Use the same comparison boundaries for:

- Work-log volume.
- Recorded effort.
- Emergency interventions.
- Completed tasks.

Preserve the existing percentage-change calculation and its safe handling of zero previous values.

Keep the distinction between recorded effort and elapsed working time.

4. Dashboard presentation

Make the comparison labels explicit.

Examples:

- "Week to date vs previous week (same days)"
- "Month to date vs previous month (same days)"

Do not imply that a partial reporting period is a complete period.

Keep existing cards, charts, colors, filters, drilldowns, and executive report functionality.

Update the executive report comparison wording to match the actual comparison periods.

5. Tests

Add or update unit tests covering:

- Wednesday versus previous Monday–Wednesday.
- Friday versus previous Monday–Friday.
- First day of a new month.
- Mid-month comparison.
- March 31 versus February 28.
- March 31 versus February 29 in a leap year.
- Zero previous-period values.
- Empty current and previous periods.
- Correct handling of local dates and timezone boundaries.

Use a controllable reference date in tests rather than relying on the actual system date.

6. Safety

- No database migration.
- No changes to photo capture or attachment handling.
- No changes to backup/restore.
- No unrelated refactoring.
- Preserve all existing functionality.

Run the unit tests and debug APK build.

At completion, report the files changed, tests passed, and build status.
