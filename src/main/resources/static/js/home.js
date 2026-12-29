(() => {
    const root = document.querySelector("[data-home-try]");
    if (!root) {
        return;
    }

    const texts = root.dataset;
    const title = root.querySelector("[data-try-title]");
    const input = root.querySelector("[data-try-input]");
    const target = root.querySelector("[data-try-target]");
    const button = root.querySelector("[data-try-button]");
    const verdict = root.querySelector("[data-try-verdict]");
    const why = root.querySelector("[data-try-why]");
    const tasks = [
        { answer: 0.35, why: texts.why1 },
        { answer: 0.07, why: texts.why2 },
        { answer: 0.8, why: texts.why3 }
    ];
    // Рукой точно попасть в сотую трудно, поэтому засчитываем промах до 0,02.
    const tolerance = 0.025;
    let index = 0;
    let state = "answering"; // answering | wrong | correct

    const format = (value) => String(Number(value)).replace(".", ",");

    function reset() {
        state = "answering";
        target.hidden = true;
        verdict.textContent = "";
        why.textContent = "";
        button.textContent = texts.check;
    }

    function check() {
        const task = tasks[index];
        const difference = Number(input.value) - task.answer;
        state = Math.abs(difference) < tolerance ? "correct" : "wrong";

        target.style.setProperty("--at", task.answer);
        target.firstElementChild.textContent = format(task.answer);
        target.hidden = false;
        verdict.textContent = state === "correct"
            ? texts.correct
            : (difference > 0 ? texts.left : texts.right).replace("{n}", format(input.value));
        why.textContent = task.why;
        button.textContent = state === "correct" ? texts.next : texts.retry;
    }

    // Сдвинул точку после проверки: старый вывод к ней уже не относится.
    // После верного ответа оставляем кнопку следующего числа.
    input.addEventListener("input", () => {
        if (state === "wrong") {
            reset();
        }
    });

    button.addEventListener("click", () => {
        if (state === "answering") {
            check();
            return;
        }
        if (state === "correct") {
            index = (index + 1) % tasks.length;
            title.textContent = texts.title.replace("{n}", format(tasks[index].answer));
            input.value = "0.5";
        }
        reset();
    });
})();
