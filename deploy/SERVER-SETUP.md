# Setting up Hearth on your server (over SSH)

From nothing to Hearth on your phone. Takes about 20 minutes, most of it the first image build.
Every command runs on the server unless a step says otherwise.

## What you need

- The Ubuntu server, with Docker installed and SSH access.
- A Tailscale account, with the Tailscale app on your phone, signed in to the same account.

## 1. Connect to the server

From your laptop:

```bash
ssh you@your-server          # your user and the server's hostname or IP
```

## 2. Check Docker and Compose

```bash
docker --version
docker compose version
```

- **`docker compose` not found:** install the Compose plugin. With Ubuntu's own Docker package (`docker.io`), run `sudo apt install docker-compose-v2`. With Docker's repository (`docker-ce`), run `sudo apt install docker-compose-plugin`.
- **"permission denied" talking to the Docker daemon:** add yourself to the `docker` group, then log out and SSH back in:

  ```bash
  sudo usermod -aG docker $USER
  exit
  ```

Also make sure Git and curl are there: `sudo apt install -y git curl`.

## 3. Install Tailscale and turn on HTTPS

Skip the install if `tailscale version` already works.

```bash
curl -fsSL https://tailscale.com/install.sh | sh
sudo tailscale up
```

`tailscale up` prints a login link. Open it on your laptop and sign in with your Tailscale account.

Then in the Tailscale admin console (https://login.tailscale.com/admin/dns), turn on:

- **MagicDNS**
- **HTTPS Certificates**

Your server's address will be `https://<server-name>.<tailnet-name>.ts.net`.

> **SSH tip:** once Tailscale is up, you can SSH in from anywhere on your tailnet with `ssh you@<server-name>`.

## 4. Find your Tailscale login

```bash
tailscale whois $(tailscale ip -4)
```

Note the value after **`Name:`** in the `User:` section, for example `you@github` or `you@gmail.com`. That login is the only one Hearth will accept.

## 5. Get the code

```bash
git clone https://github.com/pavanmani/Hearth.git ~/hearth
cd ~/hearth
```

If the repository is private, Git asks for your GitHub username and a personal access token (not your password). Create the token at GitHub → Settings → Developer settings → Personal access tokens, with read access to this repository.

## 6. Configure

```bash
cp .env.example .env
nano .env
```

Set `HEARTH_TAILSCALE_LOGIN` to the login from step 4, then save (Ctrl+O, Enter, Ctrl+X).

## 7. Build and start

```bash
deploy/deploy.sh
```

The first build downloads the Node and .NET images and takes several minutes; later ones reuse the cache. It ends with `Hearth is up on 127.0.0.1:5080.`

The container restarts on its own after a crash or a server reboot.

## 8. Put it on your tailnet with HTTPS

```bash
sudo tailscale serve --bg 5080
sudo tailscale serve status
```

`status` shows your `https://….ts.net` address. This setting survives reboots. **Don't** use `tailscale funnel` for this: that would put Hearth on the public internet.

## 9. Check that it's locked down

On the server:

```bash
curl -s http://127.0.0.1:5080/api/health                     # {"status":"ok"}
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:5080/api/recipes    # 401: no Tailscale login
```

From your laptop on the same Wi-Fi/LAN (use the server's LAN IP, e.g. from `hostname -I` on the server):

```bash
curl -m 5 http://<server-lan-ip>:5080/api/health      # must fail: not reachable outside the server
```

From your laptop **on the tailnet** (signed in to Tailscale):

```bash
curl -s https://<server-name>.<tailnet-name>.ts.net/api/health                # {"status":"ok"}
curl -s -o /dev/null -w '%{http_code}\n' \
  -H 'Tailscale-User-Login: someone@else' https://<server-name>.<tailnet-name>.ts.net/api/recipes
```

The last one must print **200** if your laptop is signed in as you (Tailscale replaced the fake header with your real login), or **401** otherwise. It must never let a fake login through.

## 10. Install on your phone

With the Tailscale app connected, open `https://<server-name>.<tailnet-name>.ts.net`:

- **Android (Chrome):** menu ⋮ → **Install app** (or **Add to Home screen**).
- **iPhone (Safari):** Share → **Add to Home Screen**.

The first visit loads the starter recipes and habits.

## 11. Nightly backups

Run one by hand:

```bash
cd ~/hearth
mkdir -p backups
docker compose run --rm backup          # "Backed up to hearth-….db.gz"
ls backups
```

Then schedule it for 03:30 every night:

```bash
(crontab -l 2>/dev/null; echo "30 3 * * * cd $HOME/hearth && docker compose run --rm backup >> $HOME/hearth/backups/backup.log 2>&1") | crontab -
crontab -l
```

Backups on the server's own disk don't survive that disk dying. Copy `~/hearth/backups` somewhere else now and then, e.g. from your laptop: `scp -r you@your-server:hearth/backups ./hearth-backups`.

## 12. Nightly money reminder (push)

Hearth can send your phone a notification every night (21:30 by default) to settle the day's money. It needs a key pair, made once:

```bash
cd ~/hearth
docker compose run --rm hearth generate-vapid-keys
```

It prints two lines, `HEARTH_VAPID_PUBLIC=…` and `HEARTH_VAPID_PRIVATE=…`. Paste both into `.env`, and set `HEARTH_VAPID_SUBJECT=mailto:` followed by an email address of yours (push services use it only to contact the sender). Then restart:

```bash
deploy/deploy.sh
```

On your phone, open Hearth (installed to the home screen) → Settings → **Money reminder** → **Get it on this phone**, allow notifications, then **Send a test**.

- The private key is a secret: keep `.env` out of git (it already is) and don't paste it anywhere else. If you make new keys, every phone has to tap **Get it on this phone** again.
- The server sends the notification through Google's push service, so it needs outbound internet. The content is encrypted end to end; only your phone can read it. Hearth itself stays reachable only over Tailscale.
- The notification shows the day's spending total. To hide it on the lock screen, use Android's lock screen notification settings.

## Updating later

```bash
ssh you@your-server
cd ~/hearth
git pull
deploy/deploy.sh
```

Your data is in the `hearth-data` Docker volume, so it survives rebuilds. If an update misbehaves, `deploy/deploy.sh rollback` returns to the previous image.

## Handy commands

| What | Command |
| --- | --- |
| Logs | `docker compose logs -f hearth` |
| Status | `docker compose ps` |
| Stop / start | `docker compose stop hearth` / `docker compose start hearth` |
| Back up now | `docker compose run --rm backup` |
| Restore | see README → Backups |

**Never** run `docker compose down -v` or `docker volume rm hearth-data`: that deletes the database.
