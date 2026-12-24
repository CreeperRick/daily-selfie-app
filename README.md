# Daily

## Server
All commands are run from inside the `server` folder. Run them one block at a time.

    cd ~/daily-selfie-app/server
    sudo apt install ffmpeg python3-venv
    python3 -m venv .venv
    .venv/bin/pip install -r requirements.txt

Make an account for yourself, then one for each friend (it asks for a password, at least 8 characters):

    .venv/bin/python users.py add nyrox

Optional test account (username `test`, password `test1234`). If your `server` folder is from an older zip, first copy the new `users.py` from `daily-selfie-app.zip` into it. Then, from that folder:

    .venv/bin/python users.py add-test

The password is public in this file, so remove it when you're done: `.venv/bin/python users.py remove test`.

Test it (stop with Ctrl+C):

    .venv/bin/uvicorn server:app --host $(tailscale ip -4) --port 8000

Always use the `.venv/bin/` commands. Never use `pip --break-system-packages`.

### "Address already in use"
Something is already listening on port 8000. See what it is:

    sudo ss -ltnp 'sport = :8000'

If the Daily service is already installed, that's it: `systemctl status daily`. Then there is nothing to start by hand.
If it is another program, use `--port 8001` above, change `8000` in `install-service.sh` and in the Tailscale grant, and enter `:8001` in the app.

### Start automatically on boot
After the steps above (stop the test server with Ctrl+C first):

    sudo sh install-service.sh

It now starts whenever the server powers on, and restarts if it crashes. No login needed.

    systemctl status daily          # is it running?
    journalctl -u daily -f          # live log
    sudo systemctl restart daily    # after updating the code
    sudo systemctl disable --now daily    # turn it off

If you move the folder, run the installer again.

Year-end video (cron, `crontab -e`, runs 1 January at 03:00 for the previous year):

    0 3 1 1 * cd /home/YOU/daily-selfie-app/server && .venv/bin/python wrapped.py

Manual: `.venv/bin/python wrapped.py 2026`. Output lands in `server/data/wrapped/`.

## Tailscale (built into the app)
Phones don't need the Tailscale app. In the admin console, under Access controls:

1. Add `"tagOwners": {"tag:selfie": ["autogroup:admin"]}`.
2. Change any allow-everything rule (source `*`) to source `autogroup:member`, or friends can reach all your devices.
3. Add a grant: `{"src": ["tag:selfie"], "dst": ["<server IP>"], "ip": ["tcp:8000"]}`.

Then under Settings > Keys, make one auth key per person: not reusable, not ephemeral, tag `tag:selfie`.
To cut someone off, remove their device there and run `.venv/bin/python users.py remove name`.

## Phone app
1. Install Go and, in Android Studio's SDK Manager, the NDK.
2. Run `android\build-tailscale.bat` (once, or to update Tailscale).
3. Open `android` in Android Studio and build the APK (arm64 phones only).
4. In the app enter `<server IP>:8000`, username, password and auth key, then tap "Log in and upload".
