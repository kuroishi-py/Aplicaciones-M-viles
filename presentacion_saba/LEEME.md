# presentacion_saba

Todo lo necesario para presentar y defender **Saba Terreno** (DSY1105).

| Archivo | Qué es |
|---|---|
| [`presentacion.html`](presentacion.html) | La presentación completa, 15 diapositivas. **Se abre con doble clic.** |
| [`guion.md`](guion.md) | El guion repartido por integrante, con tiempos y preguntas probables |
| `fuente/` | Las diapositivas por separado, por si hay que editarlas |

---

## Cómo presentar

Doble clic en `presentacion.html` y se abre en el navegador. No necesita
internet ni instalar nada: las tipografías van dentro del archivo.

| Tecla | Qué hace |
|---|---|
| `→` `espacio` `AvPág` | Siguiente diapositiva |
| `←` `RePág` | Anterior |
| `Inicio` / `Fin` | Primera / última |
| `N` | Muestra u oculta las **notas del orador** |
| `F` | Pantalla completa |

Las notas del orador traen, para cada diapositiva, qué decir, qué mostrar en
pantalla en ese momento y las respuestas a las preguntas probables. **Solo las
ve quien presenta**, al apretar `N`; el público ve la diapositiva limpia.

> Para proyectar: abre `presentacion.html`, aprieta `F` y navega con las
> flechas. Si quieres leer las notas mientras proyectas, abre el archivo **dos
> veces** en dos ventanas, deja una en pantalla completa en el proyector y la
> otra con las notas abiertas en tu pantalla. Cada ventana recuerda en qué
> diapositiva va a través de la dirección (`…/presentacion.html#d7`).

---

## Si hay que cambiar algo

Las diapositivas están en `fuente/diapositivas/`, una por archivo, y los
estilos compartidos en `fuente/deck.css`. El orden y los títulos están en
`fuente/deck.json`.

Después de editar hay que volver a armar `presentacion.html`. Lo más simple es
pedírselo a quien generó la carpeta, o editar directamente el bloque de la
diapositiva dentro de `presentacion.html`, que es el mismo HTML.

**Una medida que conviene respetar:** cada diapositiva es un lienzo de
1920×1080 px con márgenes de 128 px, y con pie de página el contenido no debe
pasar de los **920 px** de alto. Si se pasa, el texto queda cortado al
proyectar. Las 15 están verificadas dentro de ese límite.

---

## Antes de presentar

- [ ] Microservicios levantados: `cd ../backend && ./iniciar.sh`
- [ ] App corriendo en el emulador
- [ ] Tres pestañas abiertas: `localhost:8001/docs`, `localhost:8002/docs` y el
      repositorio en GitHub
- [ ] Cada integrante leyó [`../docs/defensa.md`](../docs/defensa.md) completo,
      no solo su bloque del guion

**Recuerda:** la defensa de la pauta es **individual**, 15 minutos por
estudiante y sobre el proyecto completo. Este guion ordena la presentación
grupal, pero cada uno responde por todo.
