/* Найденные уроки уже на странице; подсказка и недостающий урок пишутся отдельно и друг друга не ждут. */
(() => {
    const { render, post } = window.DamulabTutorMarkdown;
    const errorText = (root, error) => error.code?.startsWith("tutor_limit") ? root.dataset.errorLimit
        : error.code === "tutor_not_configured" ? root.dataset.errorConfig
        : root.dataset.errorGeneral;
    const query = (root) => {
        const form = new FormData();
        form.append("query", root.dataset.query);
        return form;
    };

    const hint = document.getElementById("tutor-hint");
    if (hint) {
        const target = document.getElementById("tutor-hint-text");
        post("/api/student/tutor/hint", query(hint))
            .then((payload) => render(target, payload.text))
            .catch((error) => target.textContent = errorText(hint, error));
    }

    const lesson = document.getElementById("tutor-new-lesson");
    if (lesson) {
        const status = lesson.querySelector("p");
        post("/api/student/tutor/lessons", query(lesson)).then((payload) => {
            const card = document.createElement("a");
            card.className = "lecture-subject-card";
            card.href = `/student/ai-lessons/${payload.id}`;
            const copy = document.createElement("span");
            copy.className = "lecture-subject-copy";
            const title = document.createElement("strong");
            title.textContent = payload.title;
            const badge = document.createElement("small");
            badge.className = "tutor-badge";
            badge.textContent = lesson.dataset.badge;
            copy.append(title, badge);
            const arrow = document.createElement("span");
            arrow.className = "chev";
            arrow.setAttribute("aria-hidden", "true");
            arrow.textContent = "›";
            card.append(copy, arrow);
            status.replaceWith(card);
        }).catch((error) => {
            // Запрос не об учёбе: урока нет, и это не сбой.
            status.className = "muted-line";
            status.textContent = error.code === "tutor_not_a_lesson" ? lesson.dataset.empty : errorText(lesson, error);
        });
    }
})();
