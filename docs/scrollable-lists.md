# Specific, generated rules below

When implementing drag-and-drop reordering in scrollable lists (e.g. LazyColumn/LazyRow):

- Always clamp the visual drag offset within viewport boundaries so dragged items remain visible when pulled past list edges.
- On drag end or gesture interruption (onDragCancel), ensure the target item index is scrolled into view if auto-scrolling was interrupted.
