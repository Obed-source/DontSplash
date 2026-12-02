<p align="center"><img src="docs/images/banner_es.png" alt="DontSplash"></p>

**DontSplash** es un minijuego de parkour sobre agua para Minecraft, inspirado en el juego DontSplash de Roblox. Cruza cada nivel saltando de plataforma en plataforma sin caer al agua: abajo, The Pumpkin escucha cada salpicadura.

Funciona en **Paper, Purpur y Folia, de 1.21.4 a 26.x**. No necesita otros plugins: Vault, PlaceholderAPI y Citizens se usan si están instalados.

[Wiki completa](https://github.com/Obed-source/DontSplash/wiki) · [Descargar la última versión](https://github.com/Obed-source/DontSplash/releases/latest) · [Discord de soporte](https://discord.gg/Gwwqu9c4rz)

---

<p align="center"><img src="docs/images/h_how_es.png" alt="Cómo se juega"></p>

- **Meta por nivel.** Cada nivel termina al llegar a la meta. Ganas si superas el último nivel.
- **Ruido.** Caer al agua o nadar hace ruido. Puedes tirar objetos para distraer al monstruo.
- **Herramientas.** Tienes herramientas que te ayudan a sobrevivir el nivel, como impulsos, tótems, etc.

<p align="center"><img src="docs/images/h_creature_es.png" alt="The Pumpkin"></p>
<p align="center"><img src="docs/images/creature_es.png" alt="The Pumpkin"></p>

- **Es ciego**, así que ten cuidado de hacer ruido. Se puede quedar escuchando el último ruido de su zona y busca alrededor antes de volver a deambular.
- **Va más rápido en cada nivel.** La dificultad aumenta al pasar de nivel: se vuelve más agresivo.
- **Miedo.** Si haces ruido y se acerca a ti, empiezas a sentir terror y miedo. Debes calmarte para continuar.

<p align="center"><img src="docs/images/h_hazards_es.png" alt="Peligros"></p>

- **Niebla** densa alrededor de cada jugador.
- **Peligros aleatorios por nivel**: oscuridad, ceguera o agua pesada (lentitud y sin salto). Van y vienen, y toda la partida tiene los mismos. Puedes añadir los tuyos con efectos y partículas.
- **Nubes de sangre**: manchas y niebla roja que aparecen en puntos al azar. Tocarlas cuenta como si te atrapara. Cada nivel trae más y más grandes.
- **Murciélagos** que salen alrededor de los jugadores y, de vez en cuando, atacan todos a la vez con un chillido.
- **Plataformas iluminadas**: las verdaderas brillan unos segundos; las falsas se ven igual, pero caes al agua.
- Agua de alcantarilla, viñeta oscura y música de terror durante la partida, desde el pack de recursos que el propio plugin sirve.

<p align="center"><img src="docs/images/h_matches_es.png" alt="Partidas"></p>

- Cada jugador crea su partida eligiendo mapa, máximo de jugadores, dificultad y si es pública o privada. Las privadas reciben solicitudes que el creador acepta o rechaza.
- **Sistema de mapa x arena**: se reutiliza la misma arena para cada partida creada.
- **Modo espectador** después de morir.
- Estadísticas por jugador: victorias, mejor tiempo, rachas, niveles completados, tótems usados y más, con tops.

<p align="center"><img src="docs/images/h_try_es.png" alt="Pruébalo tú mismo"></p>

Un servidor completo en un `.zip`, ya configurado, con el mapa, los plugins y todo listo para entrar a jugar.

<!-- Enlace de descarga del servidor de prueba: reemplaza la línea de abajo -->
**Descarga:** *próximamente*

<p align="center"><img src="docs/images/h_gameplay_es.png" alt="Gameplay"></p>

<!-- Video de gameplay: reemplaza la línea de abajo por la miniatura con enlace al video -->
*Video próximamente.*

<p align="center"><img src="docs/images/h_setup_es.png" alt="Crear arenas"></p>

<!-- Video del setup de una arena: reemplaza la línea de abajo por la miniatura con enlace al video -->
*Video próximamente.*

`/arena create <id>` abre el modo creador con un tutorial en el chat que te dice qué falta en cada paso y tiene botones con los comandos:

1. Inicio del nivel 1 (`/arena setspawn`).
2. Zona del nivel con la varita (dos esquinas).
3. Dónde espera la criatura (huevo).
4. Meta (`/arena setgoal`) y, si quieres, una placa de presión como decoración.
5. Plataformas verdaderas con el **palo** y falsas con la **pluma** (opcional).
6. `/arena nextlevel` para el siguiente, `/arena finish` para guardar.

`/arena edit <id>` te lleva al mapa para añadir niveles o plataformas. Mientras alguien edita un mapa, no se pueden crear partidas en él.

<p align="center"><img src="docs/images/h_shop_es.png" alt="Tienda y cosméticos"></p>

- **Tienda** de extras para la siguiente partida: más bolas de nieve, plumas, tótems, efectos o lo que configures (ítems, comandos, pociones).
- **Cosméticos**: estelas de partículas (estela, hélice, halo, órbita, nube, anillo, espiral), estelas de proyectil y color de brillo. Se compran o se dan por permiso.
- **Monedas** propias o tu economía a través de Vault. Se ganan por jugar, ganar, tiempo jugado y metas.
- Lobby con NPCs de tienda y cosméticos, hologramas con tops por jugador, marcador lateral, tablist, chat separado por lobby y partida, e ítems de hotbar con acciones.

<p align="center"><img src="docs/images/h_commands_es.png" alt="Comandos"></p>

| Comando | Para qué |
|---|---|
| `/game create\|list\|join\|random\|leave\|start\|cancel\|accept\|deny\|info` | Partidas (todos) |
| `/lobby`, `/profile`, `/cosmetics`, `/shop`, `/coins` | Jugadores |
| `/arena create\|edit\|setspawn\|setgoal\|nextlevel\|undo\|finish\|cancel\|list\|info\|tp\|delete` | Crear mapas (`dontsplash.setup`) |
| `/ds reload\|setlobby\|setwaiting\|build\|matches\|end\|hologram\|npc\|coins` | Administración (`dontsplash.admin`) |

Todos los comandos y permisos: [wiki](https://github.com/Obed-source/DontSplash/wiki/Comandos-y-permisos). Placeholders de PlaceholderAPI con `%dontsplash_...%`: [wiki](https://github.com/Obed-source/DontSplash/wiki/Placeholders).

<p align="center"><img src="docs/images/h_support_es.png" alt="Soporte"></p>

- Dudas y reportes en el [Discord](https://discord.gg/Gwwqu9c4rz).
- Idiomas incluidos: inglés y español. Copia `lang/es.yml` para traducirlo a otro.
- Si DontSplash te sirve, puedes invitarme un café en [PayPal](https://paypal.me/obedmontano).

Autor: **Obed-Source**.
