# خَتْمَة — Beta 1.5.0

## Implemented in this branch
- Balanced allocation of the 604 reading pages across the selected number of days.
- Cumulative ahead/behind balance based on unique pages saved as read.
- Separate display for the last saved reading page and the number of unique pages read.
- Gregorian date in Tunisian month names and Hijri date display, with a one-day adjustment.
- Gregorian and Hijri dates in reading history.
- Native Android daily alarm scheduling, persistent foreground alarm sound, stop action, and reboot rescheduling.
- Reminder time selection inside the plan settings.

## Must pass before release
- Android build and APK signature verification.
- Test on Android 13 / Samsung A22.
- Verify exact-alarm and notification permission flows.
- Verify alarm sound persists until the explicit stop action.
- Verify alarm reschedules after reboot.
- Verify the 604-page distribution for short and long plans.
- Verify Hijri date against the Tunisian official calendar on the test date.
- Integrate the approved launcher artwork.
- Confirm offline cold start and data retention after device restart.

This is a beta candidate, not a final release until all tests above pass.
