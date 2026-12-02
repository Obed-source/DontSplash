# Resource pack

[← Home](Home.md)

The pack holds The Pumpkin's model and sounds, the sewer water, the fog, the red mist, the blood stains, the vignette and the music. DontSplash builds it on startup (`plugins/DontSplash/dontsplash_pack.zip`) and sends it to each player shortly after they join.

## Options (`config.yml` → `resource-pack`)
| Option | What it controls |
|---|---|
| `enabled` | Send the pack |
| `port` | Port of the built-in web server (8166 by default) |
| `public-host` | IP or domain players will see |
| `external-url` | Your own link to the zip; if set, the built-in server is not used |
| `required` | Kick players who decline the pack |
| `prompt` | Text on the download screen |
| `join-delay-ticks` | Wait before sending it on join |

## Players from outside
With `public-host: 127.0.0.1` it only works on the same machine. For players on other networks:
- set `public-host` to the server's public IP or domain and open the port, **or**
- upload `dontsplash_pack.zip` to a file host and put the direct link in `external-url`.

## If another plugin sends packs
DontSplash adds its pack without removing the others (from 1.20.3 the client supports several). If a plugin replaces the whole list on join, raise `join-delay-ticks`.
