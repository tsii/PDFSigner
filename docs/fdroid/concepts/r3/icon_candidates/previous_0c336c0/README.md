# Previous corrected icon set (commit 0c336c0, lane R3-ICON-FIX-A1) — kept for comparison only

The four-arch scrawl + pencil set that passed every numeric check but failed the blind 48 px reading (IC-7: "a tiny
app tile … the text 'App'"). Superseded in `direction_a_r2/` by the selected `cand_b` (lane R3-ART2). These are the
exact files of commit 0c336c0 (`git show 0c336c0:docs/fdroid/concepts/r3/direction_a_r2/<name>`):

- `icon.svg` a39d6719f62eec76097a23580cb01a85e87d34b7f2c1db61fb04152abe07094f
- `icon.png` 95556b27ee101e5f765a2d841da482941c508854a7e2d3e1cff31f883ddfca4c
- `icon_48.png` 3e25cfe9289f454863b948dda2f978cba109b831a65ed5cb696591eb05137e4a
- `icon_144.png` 544ab1a08477faa83192eb380ce2f1fc6a8cbbebb1ab7a06537758cd53a92459

`../overview.png` ("previous 0c336c0" row) was rendered from these pixels when they still lived in `direction_a_r2/`;
to re-render that row use `python3 ../gen.py --previous previous_0c336c0` (the default path now holds the promoted cand_b).
Not a store file: nothing here is or was accepted by a board.
