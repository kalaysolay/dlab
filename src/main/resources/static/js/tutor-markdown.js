/* Показывает ответ ИИ: Markdown через Marked, очистка DOMPurify, формулы $…$ через KaTeX.
 * Ответ модели недоверенный: без любой из библиотек он остаётся обычным текстом. */
window.DamulabTutorMarkdown = {
    render(target, source) {
        if (typeof window.marked?.parse !== "function" || typeof window.DOMPurify?.sanitize !== "function") {
            target.textContent = source;
            return;
        }
        // Формулы вынимаем до Marked: иначе он примет _ и * внутри них за курсив.
        const formulas = [];
        const pattern = /\$\$([\s\S]+?)\$\$|\\\[([\s\S]+?)\\\]|\\\(([\s\S]+?)\\\)|\$([^$\n]+?)\$/g;
        const text = source.replace(pattern, (match, block, bracket, paren, inline) => {
            formulas.push({ tex: block ?? bracket ?? paren ?? inline, display: Boolean(block ?? bracket) });
            return `DLFORMULA${formulas.length - 1}END`;
        });
        target.innerHTML = window.DOMPurify.sanitize(
            window.marked.parse(text, { gfm: true, breaks: true, async: false }),
            {
                ALLOWED_TAGS: ["p", "br", "strong", "em", "ul", "ol", "li", "h3", "h4", "blockquote", "code"],
                ALLOWED_ATTR: ["start"]
            }
        );
        target.classList.add("is-rendered");

        const walker = document.createTreeWalker(target, NodeFilter.SHOW_TEXT);
        const nodes = [];
        while (walker.nextNode()) nodes.push(walker.currentNode);
        for (const node of nodes) {
            const parts = node.textContent.split(/DLFORMULA(\d+)END/);
            if (parts.length === 1) continue;
            node.replaceWith(...parts.map((part, index) => {
                const formula = index % 2 ? formulas[Number(part)] : null;
                if (!formula) return document.createTextNode(part);
                const span = document.createElement("span");
                span.className = formula.display ? "tutor-formula is-block" : "tutor-formula";
                span.textContent = formula.tex;
                // trust:false запрещает ссылки и картинки внутри формул.
                try {
                    window.katex?.render(formula.tex, span, { throwOnError: false, trust: false, displayMode: formula.display });
                } catch {
                    span.textContent = formula.tex;
                }
                return span;
            }));
        }
    },

    /** Отправляет форму с CSRF; при отказе бросает ошибку с кодом сервера в поле code. */
    async post(url, form) {
        const token = document.querySelector('meta[name="_csrf"]')?.content;
        const header = document.querySelector('meta[name="_csrf_header"]')?.content || "X-CSRF-TOKEN";
        const response = await fetch(url, {
            method: "POST",
            credentials: "same-origin",
            headers: token ? { [header]: token } : {},
            body: form
        });
        if (!response.ok || response.redirected) {
            const error = new Error(`Tutor API returned ${response.status}`);
            error.code = (await response.json().catch(() => ({}))).error;
            throw error;
        }
        return response.json();
    }
};

// Готовый текст уже лежит на странице (разбор, урок): форматируем его сразу после загрузки.
document.querySelectorAll("[data-tutor-markdown]").forEach((node) =>
    window.DamulabTutorMarkdown.render(node, node.textContent));
