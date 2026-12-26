self.addEventListener("push", (event) => {
  let data = { title: "TokenLine", body: "Your turn is up." };
  try {
    if (event.data) {
      data = { ...data, ...event.data.json() };
    }
  } catch (_) {}
  event.waitUntil(
    self.registration.showNotification(data.title, {
      body: data.body,
      tag: data.tag || "tokenline-called",
      icon: "/ui/css/app.css",
    })
  );
});