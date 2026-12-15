# Security policy

## Reporting a vulnerability

Please do not report security problems in a public issue.

Use the **Report a vulnerability** button on the repository's **Security** tab. It opens a private report that only the
maintainers can read. Describe what is affected, how to reproduce it and what an attacker could do with it.

You will get an answer within a week. Once the problem is fixed and a release with the fix is out, the report is
published together with credit to you, unless you prefer to stay anonymous.

## Supported versions

Only the latest release gets security fixes. Please check that the problem still exists there before reporting.

## Scope

Ekval processes sound on the device and asks for no location or Bluetooth permission. It asks for the microphone only when the user turns on the level meter, which reads what the device plays through the Visualizer and records nothing. Things that
are in scope include, for example:

- another app on the device being able to change Ekval's settings or turn its effect on or off,
- WebDAV sign-in details stored unencrypted, written to logs or sent anywhere other than the server the user entered,
- an imported preset, backup or correction file that makes the app crash or run code,
- data leaving the device without the user asking for it.
