# Three-minute offline demonstration

Prepare a dedicated phone with the signed APK, an assigned synthetic AWW, one fictional child with consent and no pending changes. Prepare separate supervisor and caregiver sessions. Check the hostname and version. Disable notification previews. Use a second camera on a steady support for secure screens. Keep screen protection enabled. Pause the camera for sign-in, PINs, invitations and private notifications.

| Time | Action | Narration |
|---|---|---|
| 0:00–0:20 | Show About and help. Switch to Hindi and back. | “This is BalMitr 1.0.0. All records in this demonstration are fictional.” |
| 0:20–0:40 | Select the centre and open an existing child. Show the last visit and initial count. | “I check for an existing entry before recording another visit.” |
| 0:40–1:15 | Enable airplane mode. Confirm Wi-Fi is off. Save one new synthetic visit for an unused date. Show the pending item. | “The visit is on this phone. The assessment is provisional until sync.” |
| 1:15–1:40 | Reopen immediately. Pause recording during unlock. Return to the pending entry. | “The visit survived reopening. Offline access is time limited.” |
| 1:40–2:10 | Restore connectivity. Wait for automatic sync. Refresh twice and compare counts. | “There is exactly one additional measurement. I can check whether the server has finished calculating growth.” |
| 2:10–2:35 | Show the supervisor's filtered month and the report preview. | “Coverage counts children. An extra visit for an already measured child need not increase coverage.” |
| 2:35–3:00 | Show the caregiver summary and next visit. | “The family can read the linked record and request corrections from the worker.” |

If sync takes longer, retain the real wait or label a cut with elapsed time. If the visit duplicates or disappears, stop and file a defect. Never stage a success screen.

## Evidence to deliver

Save the video as BalMitr-offline.mp4 outside Git. Review every frame and the audio before sharing. Collect five cropped JPG or PNG images matching the manual in order. Use the stems 01-home, 02-offline, 03-synced, 04-analytics and 05-family. Remove location metadata and check that no credentials, reflections or identifiers remain. Keep the media separate from the signed build and record its checksums after review.

## Illustrated manual

From the repository root, point the script at your five reviewed photos. It embeds the originals in the HTML file. It cannot redact images or remove metadata. Use an existing external folder for the new file.

```powershell
.\ml\.venv\Scripts\python.exe -m unittest discover -s qa\week16 -v
.\ml\.venv\Scripts\python.exe qa\week16\illustrate.py --photos "E:\Balmitr\media\photos" --output "E:\Balmitr\media\BalMitr-manual.html"
```

Open the HTML offline, inspect all five captions and images, then print to A4 PDF. Check the saved PDF for cropped images and missing Hindi letters. Open ai.html in a browser for the four AI slides. Use landscape printing for a handout.
