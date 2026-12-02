# Pack de recursos

[← Inicio](Home.md)

El pack trae el modelo y los sonidos de The Pumpkin, el agua de alcantarilla, la niebla, la niebla roja, las manchas de sangre, la viñeta y la música. DontSplash lo construye al arrancar (`plugins/DontSplash/dontsplash_pack.zip`) y lo envía a cada jugador poco después de entrar.

## Opciones (`config.yml` → `resource-pack`)
| Opción | Qué controla |
|---|---|
| `enabled` | Enviar el pack |
| `port` | Puerto del servidor web interno (por defecto 8166) |
| `public-host` | IP o dominio que verán los jugadores |
| `external-url` | Enlace propio al zip; si lo pones, no se usa el servidor interno |
| `required` | Expulsar a quien rechace el pack |
| `prompt` | Texto de la pantalla de descarga |
| `join-delay-ticks` | Espera antes de enviarlo al entrar |

## Jugadores de fuera
Con `public-host: 127.0.0.1` solo funciona en el mismo equipo. Para jugadores de otras redes:
- pon en `public-host` la IP pública o el dominio del servidor y abre el puerto, **o**
- sube `dontsplash_pack.zip` a un hosting de archivos y pon el enlace directo en `external-url`.

## Si otro plugin envía packs
DontSplash añade su pack sin quitar los demás (en 1.20.3+ el cliente admite varios). Si un plugin reemplaza toda la lista al entrar, sube `join-delay-ticks`.
