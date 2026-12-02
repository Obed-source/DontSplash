<p align="center"><img src="docs/images/banner_es.png" alt="DontSplash"></p>

**DontSplash** es un minijuego de parkour sobre agua con una criatura ciega que caza por el sonido. Los jugadores cruzan los niveles de una arena saltando de plataforma en plataforma. Cada vez que caen o nadan, el agua suena, y El Cascarón corre hacia ese ruido. Si te encuentra en el agua cerca de donde sonó, te arrastra.

Funciona en **Paper, Purpur y Folia, de 1.21.4 a 26.x**, con Java 21. No necesita otros plugins: Vault, PlaceholderAPI y Citizens se usan si están instalados.

[Wiki completa](https://github.com/Obed-source/DontSplash/wiki) · [Descargar la última versión](https://github.com/Obed-source/DontSplash/releases/latest) · [Discord de soporte](https://discord.gg/Gwwqu9c4rz)

---

<p align="center"><img src="docs/images/h_how_es.png" alt="Cómo se juega"></p>
<p align="center"><img src="docs/images/how_es.png" alt="Cómo se juega en 4 pasos"></p>

- **Meta por nivel.** Cada nivel termina al pasar por su meta. Llegar a la última gana la partida.
- **Ruido.** Caer al agua o nadar hace ruido. Una bola de nieve hace ruido donde cae, así que sirve para mandar a la criatura lejos.
- **Herramientas.** La pluma te impulsa hacia donde miras. Cada tótem que tengas en la mano te salva una vez: vuelves al inicio del nivel en lugar de quedar fuera.
- **Empujones.** En los niveles que tú eliges, los jugadores pueden empujarse entre sí. Nunca se hacen daño.

<p align="center"><img src="docs/images/h_creature_es.png" alt="La criatura"></p>
<p align="center"><img src="docs/images/creature_es.png" alt="El Cascarón"></p>

El Cascarón es un modelo propio con animaciones: camina, ruge, golpea el agua y agarra a su víctima. Hay uno por nivel en cada partida y solo lo ven los jugadores de esa partida.

- Es ciego. No te ve, te oye. Investiga el último ruido de su zona y busca alrededor antes de volver a deambular.
- Va más rápido en cada nivel. La dificultad de la partida decide cuánto: velocidad al principio y al final, cuánto oye y a qué distancia del ruido atrapa.
- No se le puede golpear, y los proyectiles lo atraviesan.
- Cuando está cerca de ti, la pantalla se tiñe de rojo, el corazón late cada vez más fuerte, se oye una respiración pesada y la pantalla tiembla. Si oye un ruido tuyo, lo notas al instante.

<p align="center"><img src="docs/images/h_platforms_es.png" alt="Plataformas iluminadas"></p>
<p align="center"><img src="docs/images/platforms_es.png" alt="Plataformas verdaderas y falsas"></p>

Un tipo de nivel para memorizar el camino. Desde el modo creador marcas qué plataformas son **verdaderas** y cuáles son **falsas** con un clic sobre cada una:

- Las verdaderas brillan juntas unos segundos y luego se apagan. El ciclo se repite y lo ven solo los jugadores de ese nivel.
- Las falsas se ven idénticas, pero al pisarlas caes al agua y haces ruido.
- En esos niveles los jugadores juegan con oscuridad y lentitud intermitente.

Los tiempos, el color del brillo y los efectos se cambian en `game.yml`. También hay un modo en que se encienden una tras otra en orden.

<p align="center"><img src="docs/images/h_hazards_es.png" alt="Peligros"></p>

- **Niebla** densa alrededor de cada corredor.
- **Peligros aleatorios por nivel**: oscuridad, ceguera o agua pesada (lentitud y sin salto). Van y vienen, y toda la partida tiene los mismos. Puedes añadir los tuyos con efectos y partículas.
- **Nubes de sangre**: manchas y niebla roja que aparecen en puntos al azar. Tocarlas cuenta como si te atrapara la criatura. Cada nivel trae más y más grandes.
- **Murciélagos** que salen alrededor de los jugadores y, de vez en cuando, atacan todos a la vez con un chillido y empujones.
- Agua de alcantarilla, viñeta oscura y música de terror durante la partida, desde el pack de recursos que el propio plugin sirve.

<p align="center"><img src="docs/images/h_matches_es.png" alt="Partidas"></p>

- Cada jugador crea su partida eligiendo mapa, máximo de jugadores, dificultad y si es pública o privada. Las privadas reciben solicitudes que el creador acepta o rechaza.
- Varias partidas pueden usar **el mismo mapa al mismo tiempo**. Cada una ve solo a sus jugadores, su criatura, sus nubes y sus murciélagos.
- Los eliminados siguen mirando como espectadores, desde la cámara de otro jugador.
- Estadísticas por jugador: victorias, mejor tiempo, rachas, niveles completados, tótems usados y más, con tops.

<p align="center"><img src="docs/images/h_setup_es.png" alt="Crear arenas"></p>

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
| `/arena create\|edit\|setspawn\|setgoal\|nextlevel\|undo\|push\|finish\|cancel\|list\|info\|tp\|delete` | Crear mapas (`dontsplash.setup`) |
| `/ds reload\|setlobby\|setwaiting\|build\|matches\|end\|hologram\|npc\|coins` | Administración (`dontsplash.admin`) |

Todos los comandos y permisos: [wiki](https://github.com/Obed-source/DontSplash/wiki/Comandos-y-permisos). Placeholders de PlaceholderAPI con `%dontsplash_...%`: [wiki](https://github.com/Obed-source/DontSplash/wiki/Placeholders).

<p align="center"><img src="docs/images/h_support_es.png" alt="Soporte"></p>

- Dudas y reportes en el [Discord](https://discord.gg/Gwwqu9c4rz).
- Idiomas incluidos: inglés y español. Copia `lang/es.yml` para traducirlo a otro.
- Si DontSplash te sirve, puedes invitarme un café en [PayPal](https://paypal.me/obedmontano).

Autor: **Obed-Source**.
