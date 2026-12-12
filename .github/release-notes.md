## Opening BookLoom the first time

These archives are not signed, so macOS and Windows warn before the first start. Each archive unpacks to a folder you
can put anywhere.

**macOS.** Unpack the archive and try to open `BookLoom.app`. When macOS refuses, open System Settings, then Privacy &
Security, scroll to the Security section, choose **Open Anyway** (offered for about an hour) and enter your password.
Or remove the download flag in Terminal and open the app again:

```
xattr -dr com.apple.quarantine BookLoom.app
```

**Windows.** Unzip the archive and run `BookLoom\BookLoom.exe`. When SmartScreen shows "Windows protected your PC",
choose **More info**, then **Run anyway**.

**Linux.** Unpack the archive and run `BookLoom/bin/BookLoom`.

These archives were built by the release run, not started by it.

BookLoom is private when used with local models: the book stays on this computer. With a provider outside this
computer, the text being translated is sent to that provider's host, which is your own choice.

`SHA256SUMS` lists the checksum of each archive.
