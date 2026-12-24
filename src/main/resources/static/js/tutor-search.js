/* Уроки уже на странице; подсказка ИИ догружается отдельно и не задерживает их. */
(async () => {
    const root = document.getElementById("tutor-hint");
    if (!root) return;
    const target = document.getElementById("tutor-hint-text");
    const form = new FormData();
    form.append("query", root.dataset.query);
    try {
        const payload = await window.DamulabTutorMarkdown.post("/api/student/tutor/hint", form);
        window.DamulabTutorMarkdown.render(target, payload.text);
    } catch (error) {
        target.textContent = error.code?.startsWith("tutor_limit") ? root.dataset.errorLimit
            : error.code === "tutor_not_configured" ? root.dataset.errorConfig
            : root.dataset.errorGeneral;
    }
})();
