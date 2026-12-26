

## 24. 0.5.51 (versionCode 74), 2026-12-25 - NOT built or tested
Base: Hibiki-0.5.50-build73-fixed. Zip: Hibiki-0.5.51-build74.zip.
- Items 1-9 of the prompt were already in 0.5.49/50 (code not changed now, not re-tested).
- Item 10: VideoSwitch.swapCurrent now uses setMediaItems (atomic) plus a swapping guard in sync(). Cause is inferred from code, not reproduced.
- Item 11: full screen dialog is rebuilt per orientation; cutout mode SHORT_EDGES.
- The prompt file received was cut off inside item 11; anything after it was not seen.
