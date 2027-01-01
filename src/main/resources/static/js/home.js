(() => {
    const root = document.querySelector("[data-home-try]");
    if (!root) {
        return;
    }

    const texts = root.dataset;
    const find = (name) => root.querySelector(`[data-try-${name}]`);
    const title = find("title");
    const hint = find("hint");
    const button = find("button");
    const skip = find("skip");
    const verdict = find("verdict");
    const why = find("why");
    let state = "answering"; // answering | wrong | correct

    const format = (value) => String(Number(value)).replace(".", ",");
    const fill = (text, values) => text.replace(/\{(\w)\}/g, (_, key) => values[key]);
    const random = (from, to) => from + Math.floor(Math.random() * (to - from + 1));

    function shuffle(items) {
        const result = [...items];
        for (let i = result.length - 1; i > 0; i--) {
            const j = random(0, i);
            [result[i], result[j]] = [result[j], result[i]];
        }
        return result;
    }

    // Примеры внутри задания идут по кругу со случайного места, чтобы не повторяться подряд.
    function cycle(items) {
        let index = random(0, items.length - 1);
        return () => items[index++ % items.length];
    }

    function resetVerdict() {
        state = "answering";
        verdict.textContent = "";
        why.textContent = "";
        button.textContent = texts.check;
        skip.hidden = false;
    }

    // Ответ изменили после проверки: старый вывод к нему уже не относится.
    function answerChanged() {
        if (state !== "correct") {
            resetVerdict();
        }
    }

    /*
     * У каждого задания: start() показывает новый пример и возвращает заголовок,
     * check() возвращает { correct, text } или { empty }, retry() готовит новую попытку.
     */
    function lineGame(panel) {
        const input = find("input");
        const ticks = [...find("ticks").children];
        const target = find("target");
        const next = cycle([
            { answer: 0.35, why: panel.why1 },
            { answer: 0.05, why: panel.why2 },
            { answer: 0.8, why: panel.why3 }
        ]);
        let task;

        // Номер деления целый, поэтому сравниваем его, а не дробные значения.
        const tickOf = (value) => Math.round(Number(value) * 20);
        const mark = () => ticks.forEach((tick, i) => tick.classList.toggle("is-active", i === tickOf(input.value)));

        input.addEventListener("input", () => {
            target.hidden = true;
            mark();
            // Точку сдвинули и после верного ответа: проверяем заново.
            resetVerdict();
        });

        return {
            start() {
                task = next();
                input.value = "0.6";
                target.hidden = true;
                mark();
                return fill(panel.title, { n: format(task.answer) });
            },
            check() {
                const difference = tickOf(input.value) - tickOf(task.answer);
                if (difference !== 0) {
                    return { text: fill(difference > 0 ? panel.left : panel.right, { n: format(input.value) }) };
                }
                target.style.setProperty("--at", task.answer);
                target.firstElementChild.textContent = format(task.answer);
                target.hidden = false;
                return { correct: true, text: task.why };
            },
            retry() {
                input.focus();
            }
        };
    }

    function timesGame(panel) {
        const input = find("answer");
        let first;
        let second;

        input.addEventListener("input", () => {
            input.value = input.value.replace(/\D/g, "");
            answerChanged();
        });
        input.addEventListener("keydown", (event) => {
            if (event.key === "Enter") {
                button.click();
            }
        });

        return {
            start() {
                // Без круглых чисел: у них нечего разбивать на десятки и единицы.
                first = random(1, 9) * 10 + random(2, 9);
                second = random(3, 9);
                input.value = "";
                input.readOnly = false;
                find("expression").textContent = `${first} × ${second} =`;
                // Неразрывные пробелы: пример не должен рваться на две строки.
                return fill(panel.title, { n: `${first}\u00a0×\u00a0${second}` });
            },
            check() {
                if (!input.value) {
                    input.focus();
                    return { empty: panel.empty };
                }
                const units = first % 10;
                const tens = first - units;
                if (Number(input.value) !== first * second) {
                    return { text: fill(panel.wrong, { a: `${tens} × ${second}`, b: `${units} × ${second}` }) };
                }
                input.readOnly = true;
                return {
                    correct: true,
                    text: fill(panel.why, {
                        a: `${tens} × ${second} = ${tens * second}`,
                        b: `${units} × ${second} = ${units * second}`,
                        c: first * second
                    })
                };
            },
            retry() {
                input.value = "";
                input.focus();
            }
        };
    }

    function endingsGame(panel) {
        const sentence = find("sentence");
        const bank = find("bank");
        // Предложения казахские в обеих версиях страницы. Знак _ стоит на месте окончания.
        const next = cycle([
            { text: "Дала_ гүл_ өсіп тұр.", answers: ["да", "дер"], extra: ["де", "дар"], translation: panel.translation1, why: panel.why1 },
            { text: "Біз мектеп_ автобус_ барамыз.", answers: ["ке", "пен"], extra: ["қа", "мен"], translation: panel.translation2, why: panel.why2 },
            { text: "Айжан кітап_ сөре_ қойды.", answers: ["ты", "ге"], extra: ["ті", "ға"], translation: panel.translation3, why: panel.why3 }
        ]);
        let task;
        let gaps;

        function put(gap, ending) {
            gap.textContent = ending;
            gap.classList.toggle("is-filled", Boolean(ending));
            gap.classList.remove("is-wrong");
            gap.setAttribute("aria-label", ending || panel.gap);
            const used = gaps.map((item) => item.textContent);
            const full = used.every(Boolean);
            [...bank.children].forEach((choice) => {
                choice.disabled = full || used.includes(choice.textContent);
            });
        }

        function makeButton(text, onClick) {
            const element = document.createElement("button");
            element.type = "button";
            element.textContent = text;
            element.addEventListener("click", () => {
                if (state !== "correct") {
                    onClick(element);
                    answerChanged();
                }
            });
            return element;
        }

        return {
            start() {
                task = next();
                gaps = [];
                bank.replaceChildren(...shuffle([...task.answers, ...task.extra]).map((ending) =>
                    makeButton(ending, () => put(gaps.find((gap) => !gap.textContent), ending))));
                sentence.replaceChildren(...task.text.split(" ").flatMap((word) => {
                    // Слово и его пропуск держим в одном span, чтобы их не разорвал перенос строки.
                    const item = document.createElement("span");
                    item.textContent = word.replace("_", "");
                    if (word.includes("_")) {
                        const gap = makeButton("", (element) => put(element, ""));
                        gap.className = "home-gap";
                        gaps.push(gap);
                        item.append(gap);
                    }
                    return [item, " "];
                }));
                gaps.forEach((gap) => put(gap, ""));
                find("translation").textContent = task.translation;
                find("translation").hidden = !task.translation;
                return panel.title;
            },
            check() {
                if (gaps.some((gap) => !gap.textContent)) {
                    return { empty: panel.empty };
                }
                const wrong = gaps.filter((gap, i) => gap.textContent !== task.answers[i]);
                wrong.forEach((gap) => gap.classList.add("is-wrong"));
                return wrong.length ? { text: panel.wrong } : { correct: true, text: task.why };
            },
            retry() {
                // Верные окончания оставляем, убираем только ошибочные.
                gaps.filter((gap) => gap.classList.contains("is-wrong")).forEach((gap) => put(gap, ""));
            }
        };
    }

    function dateGame(panel) {
        const choices = [...find("dates").children];
        const facts = [panel.fact1, panel.fact2, panel.fact3, panel.fact4];
        // answer: номер даты в списке, считая с нуля.
        const next = cycle([
            { title: panel.title1, answer: 1 },
            { title: panel.title2, answer: 2 },
            { title: panel.title3, answer: 3 }
        ]);
        let task;
        let selected;

        function select(index) {
            selected = index;
            choices.forEach((choice, i) => choice.setAttribute("aria-pressed", String(i === index)));
        }

        choices.forEach((choice, i) => choice.addEventListener("click", () => {
            if (state !== "correct") {
                select(i);
                answerChanged();
            }
        }));

        return {
            start() {
                task = next();
                select(-1);
                return task.title;
            },
            check() {
                if (selected < 0) {
                    return { empty: panel.empty };
                }
                return selected === task.answer
                    ? { correct: true, text: facts[selected] }
                    : { text: `${panel.wrong} ${facts[selected]}` };
            },
            retry() {
                select(-1);
            }
        };
    }

    const makers = { line: lineGame, times: timesGame, endings: endingsGame, date: dateGame };
    const games = shuffle([...root.querySelectorAll("[data-try-panel]")].map((panel) => ({
        panel,
        play: makers[panel.dataset.tryPanel](panel.dataset)
    })));
    let current = -1;

    function nextGame() {
        current = (current + 1) % games.length;
        games.forEach((game, i) => {
            game.panel.hidden = i !== current;
        });
        resetVerdict();
        title.textContent = games[current].play.start();
        hint.textContent = games[current].panel.dataset.hint;
    }

    button.addEventListener("click", () => {
        const { play } = games[current];
        if (state === "correct") {
            nextGame();
            return;
        }
        if (state === "wrong") {
            resetVerdict();
            play.retry();
            return;
        }
        const result = play.check();
        if (result.empty) {
            why.textContent = result.empty;
            return;
        }
        state = result.correct ? "correct" : "wrong";
        verdict.textContent = result.correct ? texts.correct : "";
        why.textContent = result.text;
        button.textContent = result.correct ? texts.next : texts.retry;
        // После верного ответа основная кнопка сама ведёт дальше, вторая не нужна.
        skip.hidden = result.correct === true;
    });
    skip.addEventListener("click", nextGame);

    nextGame();
})();
