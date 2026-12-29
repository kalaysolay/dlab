/* Диалог с репетитором: текст, фото и продолжение сохранённого разбора. */
(() => {
    const root = document.getElementById("tutor-app");
    if (!root) return;

    const { render, post } = window.DamulabTutorMarkdown;
    const messages = document.getElementById("tutor-messages");
    const thinking = document.getElementById("tutor-thinking");
    const quick = document.getElementById("tutor-quick");
    const form = document.getElementById("tutor-form");
    const input = document.getElementById("tutor-input");
    const send = document.getElementById("tutor-send");
    const errorBox = document.getElementById("tutor-error");
    const photoInputs = [...document.querySelectorAll("[data-tutor-photo]")];
    const preview = document.getElementById("tutor-preview");
    const previewImage = document.getElementById("tutor-preview-image");
    const removePhoto = document.getElementById("tutor-photo-remove");
    const newLink = document.getElementById("tutor-new");
    const deleteButton = document.getElementById("tutor-delete");
    let sessionId = root.dataset.session || null;
    let photo = null;
    let busy = false;

    const errors = {
        tutor_not_configured: "errorConfig",
        tutor_photo_invalid: "errorPhoto",
        tutor_photo_disabled: "errorPhoto",
        tutor_limit_student: "errorLimit",
        tutor_limit_total: "errorLimit",
        tutor_limit_photo: "errorPhotoLimit",
        tutor_session_full: "errorFull"
    };

    const showError = (key) => {
        errorBox.textContent = key ? root.dataset[key] : "";
        errorBox.hidden = !key;
    };

    const setBusy = (value) => {
        busy = value;
        thinking.hidden = !value;
        [send, input, ...photoInputs, removePhoto, deleteButton, ...quick.querySelectorAll("button")]
            .forEach((control) => control && (control.disabled = value));
    };

    const setPhoto = (blob) => {
        if (previewImage.src) URL.revokeObjectURL(previewImage.src);
        photo = blob;
        preview.hidden = !blob;
        if (blob) previewImage.src = URL.createObjectURL(blob);
        else previewImage.removeAttribute("src");
        // Пустое значение позволяет выбрать тот же файл ещё раз.
        photoInputs.forEach((control) => control.value = "");
    };

    // Телефон снимает 5–12 МБ. Уменьшаем до читаемого размера прямо здесь:
    // это укладывается в лимит загрузки в 1 МБ, а метаданные с координатами не покидают устройство.
    const shrink = async (file) => {
        const image = await createImageBitmap(file, { imageOrientation: "from-image" });
        const canvas = document.createElement("canvas");
        for (const [side, quality] of [[1600, 0.82], [1400, 0.7], [1100, 0.6]]) {
            const scale = Math.min(1, side / Math.max(image.width, image.height));
            canvas.width = Math.max(1, Math.round(image.width * scale));
            canvas.height = Math.max(1, Math.round(image.height * scale));
            const context = canvas.getContext("2d");
            context.fillStyle = "#fff";
            context.fillRect(0, 0, canvas.width, canvas.height);
            context.drawImage(image, 0, 0, canvas.width, canvas.height);
            const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", quality));
            if (blob && blob.size < 950_000) return blob;
        }
        throw new Error("Photo is too large");
    };

    const addMessage = (student, text, withPhoto) => {
        const article = document.createElement("article");
        article.className = `tutor-message ${student ? "is-student" : "is-tutor"}`;
        if (withPhoto) {
            const label = document.createElement("small");
            label.textContent = `📷 ${root.dataset.photoLabel}`;
            article.append(label);
        }
        const body = document.createElement("div");
        body.className = "tutor-text";
        if (student) body.textContent = text;
        else render(body, text);
        if (text) article.append(body);
        messages.append(article);
        return article;
    };

    const ask = async (text) => {
        if (busy) return;
        if (!text && !photo) {
            showError("errorEmpty");
            input.focus();
            return;
        }
        showError(null);
        const data = new FormData();
        if (sessionId) data.append("sessionId", sessionId);
        data.append("text", text);
        if (photo) data.append("photo", photo, "task.jpg");
        const question = addMessage(true, text, Boolean(photo));
        setBusy(true);
        thinking.scrollIntoView({ behavior: "smooth", block: "nearest" });
        try {
            const reply = await post("/api/student/tutor/messages", data);
            sessionId = reply.sessionId;
            // Обновление страницы вернёт ученика в этот же разбор.
            history.replaceState(null, "", `/student/tutor?session=${sessionId}`);
            input.value = "";
            setPhoto(null);
            const answer = addMessage(false, reply.text, false);
            quick.hidden = newLink.hidden = deleteButton.hidden = false;
            answer.scrollIntoView({ behavior: "smooth", block: "start" });
        } catch (error) {
            // Сервер не сохранил вопрос: убираем его из ленты, но текст и фото остаются для повтора.
            question.remove();
            showError(errors[error.code] || "errorGeneral");
        } finally {
            setBusy(false);
        }
    };

    form.addEventListener("submit", (event) => {
        event.preventDefault();
        ask(input.value.trim());
    });
    // На компьютере Enter отправляет, Shift+Enter переносит строку; на телефоне Enter остаётся переносом.
    input.addEventListener("keydown", (event) => {
        if (event.key === "Enter" && !event.shiftKey && !event.isComposing && matchMedia("(pointer: fine)").matches) {
            event.preventDefault();
            ask(input.value.trim());
        }
    });
    quick.addEventListener("click", (event) => {
        const button = event.target.closest("button");
        if (button) ask(button.textContent.trim());
    });
    photoInputs.forEach((control) => control.addEventListener("change", async () => {
        const file = control.files[0];
        if (!file) return;
        showError(null);
        try {
            setPhoto(await shrink(file));
        } catch {
            setPhoto(null);
            showError("errorPhoto");
        }
    }));
    removePhoto.addEventListener("click", () => setPhoto(null));

    // Второе нажатие вместо системного окна: случайный тап не удаляет разбор.
    deleteButton.addEventListener("click", async () => {
        if (!deleteButton.dataset.armed) {
            deleteButton.dataset.armed = "true";
            deleteButton.textContent = root.dataset.confirm;
            return;
        }
        const token = document.querySelector('meta[name="_csrf"]').content;
        const header = document.querySelector('meta[name="_csrf_header"]').content;
        const response = await fetch(`/api/student/tutor/sessions/${sessionId}`,
            { method: "DELETE", credentials: "same-origin", headers: { [header]: token } }).catch(() => null);
        if (response?.ok) location.href = "/student/tutor";
        else showError("errorGeneral");
    });
})();
