XEROX Device Mode Chooser Fix
=============================

Replace this file in your source tree:

  FCL/src/main/java/com/tungsten/fcl/xerox/XeroxDeviceMode.kt

What was fixed:
- Continue button was not responding / buttons not clearly visible
- Now the dialog shows two clear options (Mobile phone / Tablet)
- Continue button starts dimmed & disabled
- When you select one of the options, Continue becomes fully enabled and clickable
- Uses setOnShowListener for reliable button handling across Android versions

How it works now:
1. Dialog opens with title + message
2. You see radio options: Mobile phone / Tablet
3. You must select one
4. Then press Continue
5. Choice is saved and dialog closes
