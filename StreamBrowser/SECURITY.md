# Security policy

## Reporting a vulnerability

Please do not open a public issue for a security problem. Use the private reporting of this repository
(**Security** tab > **Report a vulnerability**), or contact the maintainer directly. Describe what you found, how to
reproduce it and which version of the app you used. You will get an answer as soon as possible.

## Supported versions

Only the latest release gets security fixes.

## What the app protects, and what it does not

* The app is a browser. Pages run in the system WebView, which is updated through the app store of the phone: keep
  it up to date (on most phones it is **Android System WebView** or Chrome).
* Pages cannot read local files, and they get no access to location, camera or microphone.
* The proxy that sends a stream to a Cast device listens on the local network only while a video is cast. It
  answers only devices of the local network, needs a random token that is part of every address it hands out, and
  only serves web addresses and the local files you picked.
* The app cannot protect you from what you open on a page. Do not enter passwords on pages you do not trust.
