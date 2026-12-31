# Privacy

Meguri doesn't have accounts or servers. Your finds, photos and settings stay on your phone, and in any backups you decide to save. Nothing is collected about you: there are no analytics, no ads, and no crash reports sent anywhere.

You can read the same information in the app, under Settings › Help and about › About › Privacy.

## When Meguri goes online

Meguri only connects to the internet when you use a feature that needs it, and only to these services:

| Service | When | What it receives |
|---|---|---|
| [OpenFreeMap](https://openfreemap.org/privacy/) | Showing map tiles outside the offline maps you've downloaded | The area of the map you're looking at |
| [Nominatim (OpenStreetMap)](https://osmfoundation.org/wiki/Privacy_Policy) | Searching for a place when you add or edit a collectible, or when you paste a Google Maps link | The name you searched for, and the area around you (about 50 km) so nearby places come first |
| [GitHub](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement) | Opening Regions or downloading one | The list of regions and the files you choose, from [meguri-data](https://github.com/thisisartman/meguri-data) |
| [GitHub](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement) | Reporting from a collectible's page (availability, a correction, something new) | Opens the form in your browser with that collectible filled in. Nothing is sent until you submit it there |
| [GitHub](https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement) | Once a day, only when "Check for updates" is on (Settings › Help and about; on for new installs since 0.7.2, and you can turn it off) | A request for the latest version number from [Meguri's releases](https://github.com/thisisartman/Meguri/releases), and for the list of regions from [meguri-data](https://github.com/thisisartman/meguri-data), to tell you when a region on your phone has an update. Only when you tap Update: the download of that release's APK, which Android's installer then asks you to confirm |
| [Eki kara Manhole](https://ekikaramanhole.whitebeach.org/) | Downloading card pictures | The codes of the cards |
| [Google Maps](https://policies.google.com/privacy) | Getting directions, or pasting a Google Maps link into Trip | The place you open (a pasted link is opened once to see where it leads) |
| [Google Drive](https://policies.google.com/privacy) | Backups to one file in Google Drive, when you choose it | The backup file, written to the file you picked |
| Your own server (WebDAV) | Backup to your own server, only when you set one up | The backup file, sent only to that server |
| [Google Play services](https://policies.google.com/privacy) | Your position, and the card scanner | Handled on your phone by Play services. Whether Google's location service is used to improve your position depends on your phone's own location settings, not on Meguri |

As with any website, these services can see your IP address when Meguri connects to them.

## Sending feedback

"Send feedback" (Settings › Help and about) opens your own mail app with a message ready to send to the developer. You can see everything before it goes: your note, any screenshots you picked, the app version, your Android version and phone model, and the app's log. If you'd rather not send the log, untick "Include the app log". Nothing is sent until you press Send in your mail app.

## Reporting from a collectible's page

"Report availability", "Suggest a correction" and "Add something here" open a short form in Meguri, then your own mail app with an email ready to send to the developer. It holds what you picked, your note, the collectible's name, code, place and address (for "Add something here", its map position too), the app version and the date. Your own position is never in it. Nothing is sent until you press Send in your mail app.

## Permissions

| Permission | Why Meguri asks for it |
|---|---|
| Location (while you use the app, or all the time if you turn on alerts) | To show distances and what's nearby, and to alert you when you pass something you don't have yet |
| Notifications | For those alerts |
| Running in the background and starting when the phone starts | To keep alerts working when the app is closed or the phone restarts (only while alerts are on) |
| Photos and photo location (optional) | To add photos from your gallery, and to see where a photo was taken |
| Internet and network state | For the services above (network state lets the map know whether you're online) |
| Install apps | Only when you tap Update: so Android's installer can install the new version you downloaded |

## Backups

Backups are files saved to a folder you choose, to one file in Google Drive, or to your own server (WebDAV). They hold your finds and, if you like, your photos. Card pictures are never included.

## Questions

Feel free to open an [issue](https://github.com/thisisartman/Meguri/issues) or use Send feedback in the app.
