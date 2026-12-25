/* Данные беседы принадлежат серверу. Звук живёт только в памяти вкладки до отправки/отмены. */
(() => {
    'use strict';
    const root = document.querySelector('#speaking-app');
    if (!root) return;
    const screen = document.querySelector('#sp-screen');
    const error = document.querySelector('#sp-error');
    const status = document.querySelector('#sp-status');
    const kk = root.dataset.language === 'kk';
    const words = {
        choose:['О чём поговорим?','Не туралы сөйлесеміз?'], intro:['Выбери ситуацию. Собеседник начнёт первым.','Жағдайды таңда. Әңгімені көмекші бастайды.'],
        select:['Выбрать','Таңдау'], back:['← Все ситуации','← Барлық жағдай'], start:['Начать разговор','Әңгімені бастау'],
        level:['Сложность','Күрделілік'], language:['Язык объяснений','Түсіндірме тілі'], roles:['Историю и детали можно придумать. Настоящие имена, адреса и контакты не нужны.','Оқиғаны ойдан шығаруға болады. Нақты аты-жөн, мекенжай және байланыс деректері қажет емес.'],
        active:['Продолжить','Жалғастыру'], finish:['Закончить','Аяқтау'], confirmFinish:['Закончить текущий разговор?','Әңгімені аяқтаймыз ба?'],
        turn:['Ответ','Жауап'], of:['из','/'], learner:['Ты · текст','Сен · мәтін'], agent:['DamuLab · тестовый собеседник','DamuLab · сынақ көмекшісі'],
        send:['Ответить','Жауап беру'], answer:['Твоя очередь. Ответь на вопрос выше','Сенің кезегің. Жоғарыдағы сұраққа жауап бер'],
        hint:['Подсказка','Көмек'], sample:['Подставить тестовый пример с ошибкой','Қатесі бар сынақ мысалын қою'],
        correction:['Полезное исправление','Пайдалы түзету'], dispute:['Не согласен с исправлением','Түзетумен келіспеймін'], disputed:['Оспорено — не учитывается','Даулы — есептелмейді'],
        fresh:['↓ К свежему','↓ Соңғы хабарламаға'], history:['Мои разговоры','Менің әңгімелерім'], empty:['Пока нет разговоров','Әзірге әңгіме жоқ'],
        delete:['Удалить','Жою'], deleteConfirm:['Удалить разговор и связанные замечания?','Әңгімені және ескертулерін жою керек пе?'],
        ended:['Разговор завершён','Әңгіме аяқталды'], finished:['Закончен раньше','Ертерек аяқталды'], expired:['Сессия истекла','Сессия мерзімі бітті'],
        busy:['Сохраняем…','Сақталуда…'], loading:['Загружаем…','Жүктелуде…'], trouble:['Трудности в разговорной практике','Сөйлесу жаттығуындағы қиындықтар'],
        none:['Пока нет повторяющихся замечаний. Это не оценка уровня английского.','Қайталанатын ескертулер әзірге жоқ. Бұл ағылшын тілі деңгейінің бағасы емес.'],
        recurring:['Повторяется','Қайталанады'], observed:['Есть наблюдение','Ескерту бар'], count:['независимых ответов','тәуелсіз жауап'],
        help:['Можно начать так:','Былай бастауға болады:'], demo:['В тестовом режиме проверяется только заранее подготовленный пример Past Simple. Остальные ответы сохраняются без языковой диагностики.','Сынақ режимінде тек дайын Past Simple мысалы тексеріледі. Басқа жауаптар тілдік бағалаусыз сақталады.'],
        cleared:['Текст удалён по сроку хранения','Мәтін сақтау мерзімі бойынша жойылды'],
        assisted:['С подсказкой — не учитывается как самостоятельная ошибка','Көмекпен — дербес қате ретінде есептелмейді']
    };
    words.accepted=['Принято ответов','Қабылданған жауаптар'];
    words.inProgress=['В процессе','Жалғасуда'];
    words.count=['Наблюдений по разным ответам','Әртүрлі жауаптардағы ескертулер'];
    Object.assign(words,{
        record:['🎙 Ответить голосом','🎙 Дауыспен жауап беру'],stop:['■ Закончить запись','■ Жазуды тоқтату'],
        recording:['Идёт запись','Жазылып жатыр'],recognizing:['Распознаём запись…','Жазбаны тануда…'],
        heard:['Я услышал так. Проверь и при необходимости поправь текст','Мен осылай естідім. Мәтінді тексеріп, қажет болса түзет'],
        confirmVoice:['Верно, ответить','Дұрыс, жауап беру'],again:['Перезаписать','Қайта жазу'],
        typed:['Ответить текстом','Мәтінмен жауап беру'],upload:['Выбрать аудиозапись','Аудиожазбаны таңдау'],
        cancel:['Отменить запись','Жазуды болдырмау'],retry:['Повторить отправку записи','Жазбаны қайта жіберу'],
        permission:['Разреши доступ к микрофону в браузере. Можно также выбрать запись или ответить текстом.','Браузерде микрофонға рұқсат бер. Жазбаны таңдауға немесе мәтінмен жауап беруге де болады.'],
        interrupted:['Запись прервана. Начни заново, когда будешь готов.','Жазба үзілді. Дайын болғанда қайта баста.'],
        voiceInfo:['До 60 секунд. После остановки появится текст — отправишь его после проверки. Запись обрабатывается на сервере DamuLab и затем удаляется.','60 секундқа дейін. Тоқтаған соң мәтін шығады — тексеріп, өзің жібересің. Жазба DamuLab серверінде өңделіп, содан кейін жойылады.'],
        voiceOff:['Голосовой ввод сейчас недоступен. Можно ответить текстом.','Дауыстық енгізу қазір қолжетімсіз. Мәтінмен жауап беруге болады.'],
        voiceSource:['Ты · голос, текст подтверждён','Сен · дауыс, мәтін расталды'],editedSource:['Ты · текст после правки расшифровки','Сен · танылған мәтінді түзеттің'],
        editedNote:['Текст расшифровки изменён — замечание не учитывается как самостоятельная речевая ошибка','Танылған мәтін өзгертілді — ескерту дербес сөйлеу қатесі ретінде есептелмейді'],
        requesting:['Ожидаем разрешения микрофона…','Микрофон рұқсатын күтудеміз…']
    });
    Object.assign(words,{
        liveAgent:['DamuLab · ИИ-собеседник','DamuLab · ЖИ көмекшісі'],
        liveMode:['Практика с ИИ: он может ошибаться. Проверь распознанный текст и предложенные исправления.','ЖИ-мен жаттығу: ол қателесуі мүмкін. Танылған мәтін мен ұсынылған түзетулерді тексер.'],
        stubMode:['Тестовый собеседник по сценарию. Проверяется только подготовленный пример; это не оценка уровня.','Сценарий бойынша сынақ көмекшісі. Тек дайын мысал тексеріледі; бұл тіл деңгейінің бағасы емес.'],
        liveInfo:['Исправления предлагает ИИ. Если замечание неверное, нажми «Не согласен с исправлением».','Түзетулерді ЖИ ұсынады. Ескерту қате болса, «Түзетумен келіспеймін» түймесін бас.'],
        listen:['Послушать','Тыңдау'],slow:['Помедленнее','Баяуырақ'],speechVoice:['Голос создан ИИ','Дауыс ЖИ арқылы жасалған'],
        voicing:['Загружаем озвучку. Можно уже отвечать.','Дыбыстау жүктелуде. Жауап бере беруге болады.'],
        thinking:['Собеседник готовит ответ и проверяет его…','Көмекші жауапты дайындап, тексеруде…'],
        notStored:['Сообщение не сохранено. Продолжим безопасную практику.','Хабарлама сақталмады. Қауіпсіз жаттығуды жалғастырайық.'],
        support:['Сделаем паузу','Үзіліс жасайық'],supportNote:['Сейчас важнее получить помощь взрослого. Исправления английского здесь отключены.','Қазір ересек адамның көмегі маңыздырақ. Ағылшын тілін түзету бұл жерде тоқтатылды.'],
        change:['Выбрать другую ситуацию','Басқа жағдайды таңдау'],style:['Можно сказать иначе','Басқаша айтуға болады']
    });
    words.suggested=['Предложение ИИ — пока не учитывается в сводке трудностей','ЖИ ұсынысы — әзірге қиындықтар есебіне кірмейді'];
    Object.assign(words,{
        summary:['Итог практики','Жаттығу қорытындысы'],allTurns:['Всего принятых реплик','Қабылданған барлық репликалар'],
        voiceAnswers:['Ответов с записью','Жазбасы бар жауаптар'],audioDuration:['Длительность принятых записей','Қабылданған жазбалардың ұзақтығы'],
        audioNote:['Длительность включает паузы в записи.','Ұзақтыққа жазбадағы үзілістер кіреді.'],
        helpUses:['Открыто подсказок','Ашылған көмектер'],unknown:['Нет данных','Дерек жоқ'],
        summaryTrouble:['Что можно потренировать','Нені жаттықтыруға болады'],
        independentNote:['Учитываем независимые ответы за последние 30 дней. Это наблюдения ИИ, а не оценка знаний.','Соңғы 30 күндегі дербес жауаптар есептеледі. Бұл білім бағасы емес, ЖИ ескертулері.'],
        summaryEmpty:['В этой практике пока нет подходящих независимых наблюдений. Это не означает, что ошибок не было.','Бұл жаттығуда әзірге сәйкес дербес ескертулер жоқ. Бұл қате болмады дегенді білдірмейді.'],
        practiceFocus:['Фокус этой практики','Жаттығудың бағыты'],focusNote:['Можно ещё потренировать эти темы в разговоре.','Осы тақырыптарды сөйлесу барысында тағы жаттықтыруға болады.'],
        nextFocus:['В следующей практике','Келесі жаттығуда'],practiceAgain:['Продолжить практику','Жаттығуды жалғастыру'],
        deleteAll:['Удалить всю историю','Бүкіл тарихты жою'],
        deleteAllConfirm:['Удалить все разговоры и учебные замечания разговорника? Это действие нельзя отменить.','Сөйлесу жаттығуының барлық әңгімелері мен ескертулерін жою керек пе? Бұл әрекетті қайтару мүмкін емес.']
    });
    Object.assign(words,{
        chatTitle:['Просто поболтать','Еркін әңгіме'],
        chatIntro:['Говори о чём хочешь. Тему можно менять в любой момент, ошибки не прерывают разговор.','Қалаған нәрсең туралы сөйлес. Тақырыпты кез келген уақытта ауыстыруға болады, қателер әңгімені бөлмейді.'],
        chatStart:['Начать болтать','Сөйлесуді бастау'],chatChange:['Изменить','Өзгерту'],
        lessons:['Или выбери ситуацию','Немесе жағдайды таңда'],
        chatLive:['Исправления не мешают разговору: полезные фразы покажем в конце.','Түзетулер әңгімеге кедергі болмайды: пайдалы тіркестерді соңында көрсетеміз.'],
        chatAnswer:['Твоя очередь. Ответь или предложи свою тему','Сенің кезегің. Жауап бер немесе өз тақырыбыңды ұсын'],
        pauseTitle:['Отлично поболтали!','Тамаша әңгімелестік!'],
        pauseText:['Можно закончить и посмотреть полезные фразы или поговорить ещё.','Аяқтап, пайдалы тіркестерді көруге немесе тағы сөйлесуге болады.'],
        pauseMore:['Ещё поболтаем','Тағы сөйлесейік'],pauseFinish:['Закончить и посмотреть','Аяқтап, көру'],
        phrases:['Фразы на память','Есте сақтайтын тіркестер'],
        phrasesEmpty:['Замечаний ИИ не нашёл. Это не оценка уровня, просто хорошая беседа.','ЖИ ескерту таппады. Бұл деңгей бағасы емес, жай ғана жақсы әңгіме.'],
        answers:['Ответов','Жауаптар']
    });
    Object.assign(words,{
        pose_idle:['Твоя очередь','Сенің кезегің'],pose_listen:['Слушаю','Тыңдап тұрмын'],pose_think:['Думаю','Ойланып жатырмын'],
        pose_talk:['Говорю','Айтып жатырмын'],pose_happy:['Отлично поговорили!','Тамаша әңгімелестік!'],pose_near:['Сделаем паузу','Үзіліс жасайық'],
        poseCheck:['Проверь текст','Мәтінді тексер'],
        autoSend:['Отправлять автоматически','Автоматты түрде жіберу'],
        autoSendIn:['Отправлю через','Жіберілуіне'],autoSendStop:['Исправить текст','Мәтінді түзету'],
        hideCharacter:['Скрыть барса','Барысты жасыру'],showCharacter:['Показать барса','Барысты көрсету']
    });
    if(root.dataset.stt==='deepgram')words.voiceInfo=['До 60 секунд. Запись распознаёт Deepgram без использования для обучения. Проверь текст перед отправкой собеседнику.','60 секундқа дейін. Жазбаны Deepgram оқыту үшін пайдаланбай таниды. Көмекшіге жібермес бұрын мәтінді тексер.'];
    const t = key => words[key]?.[kk ? 1 : 0] || key;
    const skillNames={
        'grammar.past_simple':['Past Simple · прошедшее время','Past Simple · өткен шақ'],
        'grammar.present_simple':['Present Simple','Present Simple'],'grammar.present_continuous':['Present Continuous','Present Continuous'],
        'grammar.present_perfect':['Present Perfect','Present Perfect'],'grammar.future':['Будущее время','Келер шақ'],
        'grammar.articles':['Артикли','Артикльдер'],'grammar.prepositions':['Предлоги','Предлогтар'],'grammar.word_order':['Порядок слов','Сөз тәртібі'],
        'grammar.agreement':['Согласование','Сөздердің қиысуы'],'grammar.plural':['Множественное число','Көпше түр'],
        'grammar.comparatives':['Сравнения','Салыстыру'],'grammar.questions':['Вопросы','Сұрақтар'],'grammar.negation':['Отрицание','Болымсыздық'],
        'grammar.verb_patterns':['Формы глаголов · to / -ing','Етістік үлгілері · to / -ing'],
        'vocabulary.word_choice':['Выбор слова','Сөз таңдау']
    };
    const skillName=code=>skillNames[code]?.[kk?1:0]||(kk?'Тілдік дағды':'Языковой навык');
    const sessionStatus = value => t(value==='PAUSED_SUPPORT'?'support':value==='ACTIVE'?'inProgress':value==='COMPLETED'?'ended':value==='EXPIRED'?'expired':'finished');
    const isSmallTalk = scenario => scenario?.mode === 'SMALL_TALK';
    const levels = [['A2',kk?'Жеңіл':'Проще'],['B1',kk?'Орташа':'Обычно'],['B2',kk?'Күрделі':'Сложнее']];
    // Уровень запоминается на устройстве: свободная беседа начинается одним нажатием, без экрана настроек.
    function savedLevel() {
        let value;try{value=localStorage.getItem('damulab-speaking-level');}catch{/* хранилище может быть запрещено */}
        return levels.some(([code])=>code===value)?value:'B1';
    }
    // Примерно пять минут разговора голосом: один раз предлагаем закончить, но не обрываем.
    const PAUSE_AFTER=10, keepTalking=new Set();
    const title = s => kk ? s.titleKk : s.titleRu;
    const api = '/api/student/speaking';
    let scenarios = [], current = null, busy = false, draft = '', pending = null, observer;
    let voice=null, recording=null, voiceEpoch=0, typing=false;
    let operation=null,operationEpoch=0,speechEpoch=0,playing=null,speechRequest=null;
    let needsSync=false;
    let automaticSpeech=true,queuedSpeech=null;
    const spokenReplies=new Set();
    // Один плеер сохраняет полученное по нажатию разрешение на звук между репликами (важно для Safari).
    const speaker=new Audio();
    const speechCache=new Map();
    // Барс украшает разговор, но не нужен для него: без файла рисунка или при скрытии всё остальное работает.
    const character=window.SpeakingCharacter?.create(speaker),mouthTracks=new Map();
    const stage=el('div','sp-stage'),stageLabel=el('span','sp-stage-label');
    let characterHidden=false,thinking=false,justFinished=null;
    try{characterHidden=localStorage.getItem('damulab-speaking-character')==='hidden';}catch{/* хранилище может быть запрещено */}
    if(character){
        const hide=el('button','sp-stage-hide','×');hide.type='button';hide.title=t('hideCharacter');hide.setAttribute('aria-label',t('hideCharacter'));
        hide.addEventListener('click',()=>showCharacter(false));stageLabel.setAttribute('aria-hidden','true');
        stage.append(character.element,stageLabel,hide);
        for(const name of ['playing','pause','ended'])speaker.addEventListener(name,()=>updateCharacter());
    }
    const mode=document.querySelector('#sp-mode');
    mode.textContent=t(root.dataset.live==='true'?'liveMode':'stubMode');
    const csrf = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content || 'X-CSRF-TOKEN';

    // Любой серверный или ученический текст вставляется через textContent, без HTML/Markdown.
    function el(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined) node.textContent = text;
        return node;
    }
    function button(label, action, primary = false) {
        const node = el('button', `button${primary ? ' primary' : ''}`, label);
        node.type = 'button'; node.disabled = busy || !!recording; node.addEventListener('click', action); return node;
    }
    function link(label, hash, className = 'button') {
        const node = el('a', className, label); node.href = hash; return node;
    }
    function setBusy(value) {
        busy = value; root.setAttribute('aria-busy', String(value));
        screen.querySelectorAll('button, textarea, select, input').forEach(node => node.disabled = value);
        status.textContent = value ? t('busy') : '';
        if(!value)thinking=false;
        updateCharacter();
        if(!value&&autoSendNow){const begin=autoSendNow;autoSendNow=null;begin();}
    }
    function showError(code) {
        const messages = {
            speaking_dialogue_unavailable:kk?'Көмекші қазір қолжетімсіз. Мәтін сақталды, қайта жіберуге болады.':'Собеседник сейчас недоступен. Текст остался в поле — можно повторить.',
            speaking_provider_failed:kk?'ЖИ қызметі жауап бермеді. Қайта жіберуге болады.':'Сервис ИИ не ответил. Можно повторить отправку.',
            speaking_provider_timeout:kk?'ЖИ жауабы тым ұзаққа созылды. Қайталап көр.':'Сервис ИИ отвечает слишком долго. Повтори попытку.',
            speaking_provider_busy:kk?'ЖИ қызметі бос емес. Сәл күте тұр.':'Сервис ИИ занят. Повтори чуть позже.',
            speaking_generation_processing:kk?'Алдыңғы жауап әлі дайындалуда. Сәл күтіп, қайтала.':'Предыдущий ответ ещё готовится. Подожди немного и повтори.',
            speaking_generation_expired:kk?'Жауапты дайындау мерзімі бітті. Қайталап көр.':'Время подготовки ответа истекло. Повтори попытку.',
            speaking_budget_student_limit:kk?'Бүгінгі жаттығу шегіне жеттің. Ертең жалғастыруға болады.':'На сегодня лимит практики исчерпан. Можно продолжить завтра.',
            speaking_budget_module_limit:kk?'Жаттығу уақытша қолжетімсіз. Кейінірек қайталап көр.':'Практика временно недоступна. Попробуй позднее.',
            speaking_cost_not_configured:kk?'Көмекші уақытша қолжетімсіз. Кейінірек қайталап көр.':'Собеседник временно недоступен. Попробуй позднее.',
            speaking_speech_daily_limit:kk?'Бүгінгі дыбыстау шегіне жеттің. Сұрақты оқуға болады.':'На сегодня достигнут лимит озвучки. Можно прочитать вопрос.',
            speaking_speech_unavailable:kk?'Дыбыстау қолжетімсіз. Сұрақты оқуға болады.':'Озвучка недоступна. Можно прочитать вопрос.',
            speech_play:kk?'Ойнату басталмады. «Тыңдау» түймесін қайта бас.':'Воспроизведение не началось. Нажми «Послушать» ещё раз.',
            speaking_voice_unavailable:t('voiceOff'), speaking_audio_size:kk?'Жазба 10 МБ-тан аспауы тиіс.':'Запись должна быть не больше 10 МБ.',
            speaking_audio_duration:kk?'0,4–60 секундтық жазбаны таңда.':'Нужна запись длительностью от 0,4 до 60 секунд.',
            speaking_audio_invalid:kk?'Бұл аудионы оқу мүмкін емес. Қайта жазып көр.':'Не удалось прочитать аудио. Попробуй записать заново.',
            speaking_audio_empty:kk?'Сөзді анық ести алмадым. Қайта жазып көр.':'Не удалось уверенно распознать речь. Попробуй перезаписать.',
            speaking_voice_failed:kk?'Дыбысты тану орындалмады. Қайталап көр.':'Не удалось распознать запись. Попробуй ещё раз.',
            speaking_voice_timeout:kk?'Дыбысты тану тым ұзаққа созылды. Қайталап көр.':'Распознавание заняло слишком много времени. Попробуй ещё раз.',
            speaking_voice_busy:kk?'Дыбысты тану бос емес. Сәлден кейін қайталап көр.':'Распознавание сейчас занято. Повтори чуть позже.',
            speaking_voice_processing:kk?'Алдыңғы жазба әлі өңделуде.':'Предыдущая запись ещё обрабатывается. Подожди немного.',
            speaking_voice_expired:kk?'Жазба мерзімі бітті. Қайта жаз.':'Черновик записи истёк или уже использован. Перезапиши ответ.',
            speaking_voice_rate_limit:kk?'Бір минутта 6 жазбадан артық емес. Сәл күте тұр.':'Не больше 6 записей в минуту. Подожди немного.',
            speaking_audio_daily_limit:kk?'Бүгінгі аудио шегіне жеттің. Мәтінмен жалғастыруға болады.':'Дневной лимит аудио исчерпан. Можно продолжить текстом.',
            speaking_active_session_exists: kk ? 'Белсенді әңгіме бар. Оны тарихтан жалғастыр.' : 'Уже есть активная беседа. Продолжи её из истории.',
            speaking_version_conflict: kk ? 'Әңгіме басқа қойындыда өзгерді. Жаңартылған сұрақты тексер.' : 'Беседа изменилась в другой вкладке. Проверь обновлённый вопрос.',
            speaking_session_closed: kk ? 'Әңгіме жабық немесе мерзімі біткен.' : 'Беседа завершена или истекло время ожидания.',
            speaking_not_found: kk ? 'Әңгіме табылмады.' : 'Беседа не найдена или недоступна.',
            speaking_pilot_required: kk ? 'Бұл бөлімге қолжетімділік әлі ашылмады.' : 'Доступ к этому разделу ещё не открыт.'
        };
        error.textContent = messages[code] || (kk ? 'Сұрау орындалмады. Мәтініңді тексеріп, қайталап көр.' : 'Не удалось выполнить запрос. Твой текст остался в поле — можно повторить попытку.');
        if(code==='speaking_sign_in'){
            error.textContent=kk?'Сессия аяқталды. Қабылданған жауаптар сақталған. ':'Время входа истекло. Принятые ответы сохранены. ';
            const login=el('a','',kk?'Қайта кіру':'Войти заново');login.href='/login';error.append(login);
        }
        error.hidden = false;
    }
    async function request(path, method = 'GET', body, key) {
        const response = await fetch(api + path, {method, credentials:'same-origin', cache:'no-store',
            signal:operation?.signal,
            headers:{'Content-Type':'application/json', ...(csrf ? {[csrfHeader]:csrf} : {}), ...(key ? {'Idempotency-Key':key} : {})},
            ...(body === undefined ? {} : {body:JSON.stringify(body)})});
        if(response.status===401||response.redirected&&new URL(response.url).pathname==='/login')throw new Error('speaking_sign_in');
        if (!response.ok) {
            const data = await response.json().catch(() => ({}));
            const failure = new Error(data.code || (response.status===403?'speaking_sign_in':'network')); failure.status = response.status; throw failure;
        }
        return response.status === 204 ? null : response.json();
    }
    async function run(action) {
        if (busy) return;
        const token=++operationEpoch;operation=new AbortController();
        const initialHash=location.hash;
        error.hidden = true; setBusy(true);
        try { await action(); }
        catch (failure) { if(token===operationEpoch)showError(failure.message); }
        finally {
            if(token!==operationEpoch)return;
            // Навигация во время запроса не должна оставлять данные старой беседы под новым URL.
            try { if(location.hash!==initialHash)await route(); }
            catch(failure){if(token===operationEpoch)showError(failure.message);}
            if(token===operationEpoch){
                setBusy(false);operation=null;
                if(needsSync&&!document.hidden)queueMicrotask(synchronizeSession);
                else if(queuedSpeech)queueMicrotask(playQueuedSpeech);
            }
        }
    }
    async function synchronizeSession(){
        if(document.hidden||busy||recording||!current||location.hash!=='#session/'+current.id)return;
        needsSync=false;
        await run(async()=>{
            const latest=await request('/sessions/'+current.id);
            // Потерянный HTTP-ответ восстанавливаем по UUID операции, не по совпадению ученических фраз.
            if(pending&&latest.turns.some(turn=>turn.requestId===pending.key)){
                pending=null;draft='';clearVoice();typing=false;
            }else if(!voice&&pending?.body.voiceAttemptId){
                // pagehide освободил звук; неподтверждённую операцию с записью не превращаем в печатный ответ.
                pending=null;draft='';typing=false;
            }else if(latest.version!==current.version){
                pending=null;
                // ASR-черновик старого вопроса нельзя незаметно превратить в независимый печатный ответ.
                if(voice){clearVoice();draft='';typing=false;}else typing=!!draft;
            }
            if(latest.status!=='ACTIVE'){clearVoice();pending=null;draft='';typing=false;}
            renderSession(latest);
        });
    }
    function showCharacter(visible) {
        characterHidden=!visible;
        try{localStorage.setItem('damulab-speaking-character',visible?'shown':'hidden');}catch{/* хранилище может быть запрещено */}
        placeCharacter();
    }
    /** Барс виден в идущем разговоре, на паузе поддержки и в только что законченной беседе, но не в старой истории. */
    function placeCharacter() {
        const head=screen.querySelector('.sp-session-head');
        document.body.classList.remove('sp-with-character');
        const wanted=!!character&&!!head&&!!current&&(['ACTIVE','PAUSED_SUPPORT'].includes(current.status)||justFinished===current.id);
        screen.querySelector('.sp-stage-show')?.remove();
        if(wanted&&!characterHidden){screen.querySelector('.sp-chat-frame').before(stage);updateCharacter();
            document.body.classList.toggle('sp-with-character',current.status==='ACTIVE');document.body.classList.toggle('sp-answered',current.acceptedTurns>0);}
        else {
            stage.remove();
            if(wanted){const show=el('button','button sp-stage-show',t('showCharacter'));show.type='button';show.addEventListener('click',()=>showCharacter(true));head.append(show);}
        }
    }
    function updateCharacter() {
        if(!stage.isConnected||!current)return;
        const value=current.status==='PAUSED_SUPPORT'?'near':playing&&!speaker.paused&&!speaker.ended?'talk':recording?.recorder?'listen':thinking?'think':justFinished===current.id?'happy':'idle';
        character.setMode(value);
        stageLabel.textContent=t(value==='idle'&&voice?.transcript?'poseCheck':'pose_'+value);
    }
    /**
     * В свободной беседе распознанный ответ уходит сам: три секунды и время на чтение длинного текста.
     * Любое касание панели останавливает отсчёт, а галочка отключает его насовсем.
     */
    let autoSend=true,countdown=null,autoSendNow=null;
    try{autoSend=localStorage.getItem('damulab-speaking-auto-send')!=='off';}catch{/* хранилище может быть запрещено */}
    function stopCountdown() {
        if(!countdown)return;
        clearInterval(countdown.timer);
        // Место кнопки сохраняем: иначе «Верно, ответить» сдвинется из-под пальца во время нажатия.
        countdown.stop.style.visibility='hidden';countdown.send.textContent=t('confirmVoice');countdown=null;
    }
    function startCountdown(composer,send,input) {
        const stop=button(t('autoSendStop'),()=>{stopCountdown();input.focus();});send.before(stop);
        const until=Date.now()+Math.min(8000,3000+input.value.length*12);
        const tick=()=>{
            const left=Math.ceil((until-Date.now())/1000);
            if(left<=0){stopCountdown();if(!busy&&!document.hidden&&send.isConnected)send.click();return;}
            send.textContent=`${t('confirmVoice')} · ${t('autoSendIn')} ${left} с`;
        };
        countdown={send,stop,timer:setInterval(tick,200)};tick();
        for(const name of ['pointerdown','keydown','input'])composer.addEventListener(name,event=>{if(event.target!==stop)stopCountdown();},{once:true});
    }
    function clearScreen() {
        stopCountdown();autoSendNow=null;
        document.body.classList.remove('sp-live-session','sp-with-character');
        stopSpeech();
        observer?.disconnect();
        screen.querySelectorAll('audio').forEach(audio=>{audio.pause();audio.removeAttribute('src');audio.load();});
        screen.replaceChildren();
    }
    function stopSpeech(){
        // Незавершённая загрузка тоже отменяется: старая реплика не должна зазвучать поверх записи или нового ответа.
        speechEpoch++;speechRequest?.abort();speechRequest=null;
        if(status.textContent===t('voicing'))status.textContent='';
        if(playing){playing.pause();playing.removeAttribute('src');playing.load();playing=null;}
    }
    function clearSpeech(){speechEpoch++;stopSpeech();for(const url of speechCache.values())URL.revokeObjectURL(url);speechCache.clear();mouthTracks.clear();}
    function queueReplySpeech(session,turnId=null){
        if(automaticSpeech&&session.speechAvailable&&session.status!=='PAUSED_SUPPORT')queuedSpeech={session,turnId};
    }
    function playQueuedSpeech(){
        const next=queuedSpeech;queuedSpeech=null;
        if(!next||!automaticSpeech||document.hidden||recording||busy||location.hash!=='#session/'+next.session.id)return;
        const key=next.session.id+'/'+(next.turnId||'first');
        if(current?.id!==next.session.id||(current.turns.at(-1)?.id||null)!==next.turnId)return;
        if(spokenReplies.has(key))return;
        // Озвучиваем только новую принятую реплику, не историю при перерисовке/возврате вкладки.
        // Если браузер запрещает autoplay после сетевого ожидания, остаётся явная кнопка «Послушать».
        spokenReplies.add(key);playQuestion(next.session,next.turnId,false);
    }
    // Озвучка не идёт через run(): пока звук загружается, ребёнок уже может записывать или печатать ответ.
    async function playQuestion(session,turnId,slow){
        if(recording)return;
        stopSpeech();error.hidden=true;
        const epoch=speechEpoch,key=session.id+'/'+(turnId||'first');
        const controller=new AbortController();speechRequest=controller;
        try{
            let url=speechCache.get(key);
            if(!url){
                if(!busy)status.textContent=t('voicing');
                const response=await fetch(`${api}/sessions/${session.id}/speech`,{method:'POST',credentials:'same-origin',cache:'no-store',signal:controller.signal,
                    headers:{'Content-Type':'application/json',...(csrf?{[csrfHeader]:csrf}:{})},body:JSON.stringify({turnId})});
                if(!response.ok){const data=await response.json().catch(()=>({}));throw new Error(data.code||'speaking_speech_unavailable');}
                const blob=await response.blob();if(epoch!==speechEpoch)return;
                url=URL.createObjectURL(blob);speechCache.set(key,url);
                // Рот готовится параллельно и не задерживает голос.
                if(character)window.SpeakingCharacter.mouthTrack(blob).then(track=>{if(speechCache.get(key)===url){mouthTracks.set(key,track);if(playing?.src===url)character.setTrack(track);}},()=>{});
            }
            if(epoch!==speechEpoch)return;
            screen.querySelectorAll('audio').forEach(audio=>audio.pause());playing=speaker;playing.src=url;character?.setTrack(mouthTracks.get(key)||null);playing.playbackRate=slow?0.75:1;
            try{await playing.play();}catch(failure){throw new Error('speech_play');}
        }catch(failure){
            // Отменённая или вытесненная озвучка не ошибка: ребёнок уже перешёл к следующему действию.
            if(epoch===speechEpoch)showError(failure.message);
        }finally{
            if(epoch===speechEpoch){speechRequest=null;if(status.textContent===t('voicing'))status.textContent='';}
        }
    }

    // При уходе со страницы/в фон останавливаем микрофон, но не запускаем распознавание.
    function clearVoice() {
        voiceEpoch++;
        if(recording) {
            recording.cancelled=true;clearInterval(recording.timer);
            if(recording.recorder?.state==='recording')recording.recorder.stop();
            recording.stream?.getTracks().forEach(track=>track.stop());recording=null;
        }
        screen.querySelectorAll('audio').forEach(audio=>{audio.pause();audio.removeAttribute('src');audio.load();});
        if(voice?.url)URL.revokeObjectURL(voice.url);
        voice=null;
    }
    async function transcribe(session,blob) {
        const epoch=voiceEpoch,hash=location.hash;
        if(!voice || voice.blob!==blob)voice={blob,key:crypto.randomUUID(),url:URL.createObjectURL(blob),version:session.version};
        const attempt=voice;
        await run(async()=>{
            attempt.failed=false;thinking=true;
            renderSession(session);status.textContent=t('recognizing');
            try {
                const response=await fetch(`${api}/sessions/${session.id}/transcriptions?expectedVersion=${attempt.version}`,{
                    method:'POST',credentials:'same-origin',cache:'no-store',signal:operation?.signal,headers:{'Content-Type':blob.type||'application/octet-stream',
                        ...(csrf?{[csrfHeader]:csrf}:{}),'Idempotency-Key':attempt.key},body:blob});
                const result=await response.json().catch(()=>({}));
                if(!response.ok){const failure=new Error(result.code||'network');failure.status=response.status;throw failure;}
                if(epoch!==voiceEpoch||hash!==location.hash)return;
                attempt.transcript=result;attempt.fresh=true;draft=result.text;pending=null;typing=true;renderSession(session);
            } catch(failure) {
                if(epoch!==voiceEpoch||hash!==location.hash)return;
                if(['speaking_version_conflict','speaking_session_closed'].includes(failure.message)) {
                    clearVoice();draft='';pending=null;
                    const updated=await request('/sessions/'+session.id);
                    if(hash===location.hash)renderSession(updated);
                    throw failure;
                }
                // Потеря сети не доказывает отказ: сохраняем ключ. Явный HTTP-отказ завершает попытку;
                // исключение — ещё идущая обработка, которую нужно перечитать тем же ключом.
                if(failure.status&&failure.message!=='speaking_voice_processing')attempt.key=crypto.randomUUID();
                attempt.failed=true;renderSession(session);throw failure;
            }
        });
    }
    async function beginRecording(session) {
        if(busy||recording)return;
        clearVoice();draft='';pending=null;error.hidden=true;
        stopSpeech();
        const epoch=voiceEpoch;
        const state={cancelled:false,stream:null,recorder:null,timer:null};recording=state;renderSession(session);
        try {
            const stream=await navigator.mediaDevices.getUserMedia({audio:{echoCancellation:true,noiseSuppression:true},video:false});
            if(state.cancelled||epoch!==voiceEpoch){stream.getTracks().forEach(track=>track.stop());return;}
            state.stream=stream;
            const mime=['audio/webm;codecs=opus','audio/mp4','audio/webm','audio/ogg;codecs=opus'].find(value=>MediaRecorder.isTypeSupported(value));
            const recorder=new MediaRecorder(stream,mime?{mimeType:mime}:{});state.recorder=recorder;
            const chunks=[];let bytes=0;
            recorder.addEventListener('dataavailable',event=>{
                if(state.cancelled||epoch!==voiceEpoch)return;
                bytes+=event.data.size;if(bytes>10*1024*1024){cancelRecording(session,'speaking_audio_size');return;}
                if(event.data.size)chunks.push(event.data);
            });
            recorder.addEventListener('stop',()=>{
                clearInterval(state.timer);stream.getTracks().forEach(track=>track.stop());
                if(recording===state)recording=null;
                if(state.cancelled||epoch!==voiceEpoch)return;
                const blob=new Blob(chunks,{type:recorder.mimeType});
                transcribe(session,blob);
            });
            recorder.addEventListener('error',()=>{if(!state.cancelled&&epoch===voiceEpoch)cancelRecording(session,'interrupted');});
            stream.getAudioTracks().forEach(track=>track.addEventListener('ended',()=>{
                if(recording===state)cancelRecording(session,'interrupted');
            }));
            state.started=Date.now();recorder.start(500);renderSession(session);
            state.timer=setInterval(()=>{
                const seconds=Math.min(60,Math.floor((Date.now()-state.started)/1000));
                const timer=screen.querySelector('.sp-recording');if(timer)timer.textContent=`● ${t('recording')} · ${seconds} / 60`;
                if(Date.now()-state.started>=59900 && recorder.state==='recording')recorder.stop();
            },200);
        } catch(failure) {
            if(state.cancelled||epoch!==voiceEpoch)return;
            clearVoice();renderSession(session);showError('permission');error.textContent=t('permission');
        }
    }
    function cancelRecording(session,code) {
        clearVoice();renderSession(session);if(code){error.textContent=words[code]?t(code):'';if(!words[code])showError(code);error.hidden=false;}
    }
    function voiceControls(composer,session) {
        if(!session.voiceAvailable){composer.append(el('p','sp-voice-info',t('voiceOff')));return;}
        const panel=el('div','sp-voice');
        if(recording) {
            panel.append(el('p','sp-recording',recording.recorder?`${t('recording')} · 0 / 60`:t('requesting')));
            if(recording.recorder){const stop=button(t('stop'),()=>{if(recording?.recorder?.state==='recording')recording.recorder.stop();},true);stop.disabled=false;panel.append(stop);}
            const cancel=button(t('cancel'),()=>cancelRecording(session));cancel.disabled=false;panel.append(cancel);
        } else if(voice?.transcript) {
            const audio=el('audio');audio.controls=true;audio.src=voice.url;audio.preload='metadata';panel.append(audio);
            panel.append(button(t('again'),()=>run(async()=>{
                await request(`/sessions/${session.id}/transcriptions/${voice.transcript.id}`,'DELETE');
                clearVoice();draft='';pending=null;typing=false;renderSession(session);
            }).then(()=>{
                if(!voice&&location.hash==='#session/'+session.id&&navigator.mediaDevices?.getUserMedia&&window.MediaRecorder)beginRecording(session);
            })));
        } else if(busy&&voice&&!voice.failed) {
            panel.append(el('p','',t('recognizing')));
        } else {
            if(navigator.mediaDevices?.getUserMedia&&window.MediaRecorder)panel.append(button(t('record'),()=>beginRecording(session),true));
            if(voice?.failed)panel.append(button(t('retry'),()=>transcribe(session,voice.blob)));
            const label=el('label','button sp-file',t('upload'));const file=el('input');file.type='file';file.accept='audio/*';file.disabled=busy;
            file.addEventListener('change',()=>{const selected=file.files[0];if(!selected)return;
                if(selected.size>10*1024*1024){showError('speaking_audio_size');file.value='';return;}
                clearVoice();draft='';pending=null;transcribe(session,selected);
            });label.append(file);panel.append(label);
            panel.append(button(t('typed'),()=>{typing=true;renderSession(session);screen.querySelector('#sp-answer')?.focus();}));
        }
        panel.append(el('small','sp-voice-info',t('voiceInfo')));composer.append(panel);
    }

    function renderCatalog() {
        current = null; clearScreen();
        const chat=scenarios.find(isSmallTalk);
        if(chat){
            const card=el('section','sp-free');const level=savedLevel();
            const start=button('💬 '+t('chatStart'),()=>startSession(chat.code,level,kk?'kk':'ru'),true);
            const setup=el('p','sp-free-level',`${t('level')}: ${levels.find(([code])=>code===level)[1]} · ${level}. `);
            setup.append(link(t('chatChange'),'#setup/'+chat.code,''));
            card.append(el('h2','',t('chatTitle')),el('p','',t('chatIntro')),start,setup);
            screen.append(card,el('h2','sp-lessons',t('lessons')),el('p','',t('intro')));
        }else screen.append(el('h2','',t('choose')),el('p','',t('intro')));
        const grid = el('section','sp-grid');
        for (const scenario of scenarios.filter(s=>!isSmallTalk(s))) {
            const card=el('article','sp-card');
            card.append(el('h2','',title(scenario)), el('small','',scenario.englishTitle),
                el('p','',kk ? scenario.descriptionKk : scenario.descriptionRu),
                link(t('select'), '#setup/' + scenario.code));
            grid.append(card);
        }
        screen.append(grid);
    }
    /** Создаёт разговор и открывает его. Потерянный ответ HTTP можно повторить тем же ключом, не создавая вторую сессию. */
    function startSession(code,level,language) {
        run(async()=>{
            const body={scenarioCode:code,level,explanationLanguage:language};
            const signature=JSON.stringify(body);
            if (!pending || pending.signature!==signature) pending={signature,key:crypto.randomUUID()};
            const session=await request('/sessions','POST',body,pending.key);
            try{localStorage.setItem('damulab-speaking-level',level);}catch{/* хранилище может быть запрещено */}
            pending=null; draft=''; current=session;queueReplySpeech(session); location.hash='#session/'+session.id;
        });
    }
    function renderSetup(code) {
        const scenario=scenarios.find(s => s.code === code);
        if (!scenario) { showError('speaking_not_found'); return; }
        clearScreen(); screen.append(link(t('back'),'#catalog','sp-back'));
        const card=el('section','sp-setup'); card.append(el('h2','',title(scenario)),el('p','',scenario.englishTitle),
            el('p','',kk ? scenario.descriptionKk : scenario.descriptionRu),el('p','',t('roles')));
        const level=el('select');
        for (const [value,label] of levels) {
            const option=el('option','',`${label} · ${value}`); option.value=value; option.selected=value===savedLevel(); level.append(option);
        }
        const language=el('select');
        for (const [value,label] of [['ru','Русский'],['kk','Қазақша']]) {
            const option=el('option','',label); option.value=value; option.selected=value===(kk?'kk':'ru'); language.append(option);
        }
        for (const [label,input] of [[t('level'),level],[t('language'),language]]) {
            const field=el('label','sp-field',label); field.append(input); card.append(field);
        }
        card.append(button(t('start'),()=>startSession(code,level.value,language.value),true)); screen.append(card);
    }

    function addAgent(chat, reaction, question,session,turnId=null,speakable=!!question) {
        if (!reaction && !question) return;
        const node=el('article','sp-message'); node.dataset.speaker='assistant';
        node.append(el('div','sp-message-label',t(session.providerMode==='LIVE'?'liveAgent':'agent')));
        if (reaction) node.append(el('p','',reaction));
        if (question) node.append(el('p','sp-question',question));
        if(speakable&&session.speechAvailable&&session.status!=='PAUSED_SUPPORT'){
            const controls=el('div','sp-actions sp-speech');controls.append(button('🔊 '+t('listen'),()=>playQuestion(session,turnId,false)),
                button('◷ '+t('slow'),()=>playQuestion(session,turnId,true)),el('small','sp-voice-info',t('speechVoice')));node.append(controls);
        }
        chat.append(node);
    }
    function noteDetails(session,note,open=false) {
        const details=el('details','sp-feedback');details.open=open;details.append(el('summary','',`${t(note.kind==='style'?'style':'correction')} · ${skillName(note.skillCode)}`));
        const change=el('p');change.append(el('del','',note.original),document.createTextNode(' → '),el('strong','',note.corrected));
        details.append(change,el('p','',note.explanation));
        if(note.assisted)details.append(el('small','',t('assisted')));
        if(note.source==='edited')details.append(el('small','',t('editedNote')));
        if(note.evidence==='suggested')details.append(el('small','',t('suggested')));
        if(note.evidence==='disputed') details.append(el('small','',t('disputed')));
        else details.append(button(t('dispute'),()=>run(async()=>{
            const updated=await request(`/sessions/${session.id}/observations/${note.id}/dispute`,'POST',{expectedVersion:session.version});renderSession(updated);
        })));
        return details;
    }
    /** До трёх исправлений разного вида: длинный список после дружеской беседы ребёнок читать не станет. */
    function memorablePhrases(session) {
        const notes=session.observations.filter(note=>note.evidence!=='disputed');
        const distinct=notes.filter((note,index)=>notes.findIndex(other=>other.skillCode===note.skillCode)===index);
        return [...distinct,...notes.filter(note=>!distinct.includes(note))].slice(0,3);
    }
    function renderSummary(parent,session) {
        const summary=session.summary,smallTalk=isSmallTalk(session.scenario);
        if(smallTalk){
            const phrases=memorablePhrases(session);parent.append(el('h2','',t('phrases')));
            if(!phrases.length)parent.append(el('p','',t('phrasesEmpty')));
            for(const note of phrases)parent.append(noteDetails(session,note,true));
        }
        parent.append(el('h2','',t('summary')));
        const facts=el('dl','sp-summary-facts');
        const duration=`${Math.floor(summary.audioSeconds/60)}:${String(summary.audioSeconds%60).padStart(2,'0')}`;
        for(const [label,value] of [['accepted',summary.acceptedAnswers],['voiceAnswers',summary.voiceAnswers],
                ['audioDuration',duration],['helpUses',summary.helpUses===null?t('unknown'):summary.helpUses]]){
            const fact=el('div');fact.append(el('dt','',t(label)),el('dd','',String(value)));facts.append(fact);
        }
        parent.append(facts,el('p','sp-voice-info',`${t('allTurns')}: ${summary.totalTurns}. ${t('audioNote')}`),
            el('h3','',t('summaryTrouble')),el('p','sp-voice-info',t('independentNote')));
        if(!summary.difficulties.length)parent.append(el('p','',t('summaryEmpty')));
        for(const item of summary.difficulties)parent.append(el('p','',`${skillName(item.skillCode)} · ${t(item.status)} · ${t('count')}: ${item.observations}`));
        if(summary.nextFocus.length){
            const focus=el('section','sp-focus');focus.append(el('h3','',t('nextFocus')),
                el('p','',summary.nextFocus.map(skillName).join(' · ')),el('p','sp-voice-info',t('focusNote')));parent.append(focus);
        }
        const actions=el('div','sp-actions');actions.append(smallTalk?button(t('pauseMore'),()=>startSession(session.scenario.code,session.level,session.language),true)
            :link(t('practiceAgain'),'#setup/'+summary.nextScenarioCode,'button primary'),link(t('back'),'#catalog'));
        parent.append(actions);
    }
    function finishSession(session) {
        run(async()=>{const finished=await request(`/sessions/${session.id}/finish`,'POST',{expectedVersion:session.version});draft='';clearVoice();renderSession(finished);});
    }
    function renderSession(session) {
        const old=screen.querySelector('.sp-chat');
        const previous=old?{top:old.scrollTop,bottom:old.scrollHeight-old.clientHeight-old.scrollTop<32,count:Number(old.dataset.count)}:null;
        // Радость уместна, только если разговор закончился сейчас, на глазах у ребёнка.
        if(current?.id===session.id&&current.status==='ACTIVE'&&['COMPLETED','ENDED'].includes(session.status))justFinished=session.id;
        current=session; clearScreen();document.body.classList.toggle('sp-live-session',session.status==='ACTIVE'); screen.append(link(t('back'),'#catalog','sp-back'));
        mode.textContent=t(session.providerMode==='LIVE'?'liveMode':'stubMode');
        const smallTalk=isSmallTalk(session.scenario),chatting=smallTalk&&session.status==='ACTIVE',goal=session.scenario.questions.length;
        const head=el('div','sp-row sp-session-head'); const copy=el('div');
        copy.append(el('h2','',title(session.scenario)),el('small','',`${session.level} · ${smallTalk?t('answers'):t('accepted')}: ${session.acceptedTurns}${smallTalk?'':' / '+goal}`));head.append(copy);
        if(session.speechAvailable){
            const label=()=>kk?'Автоматты дыбыстау: '+(automaticSpeech?'қосулы':'өшірулі'):'Автоозвучка: '+(automaticSpeech?'включена':'выключена');
            const auto=button(label(),()=>{automaticSpeech=!automaticSpeech;auto.textContent=label();auto.setAttribute('aria-pressed',String(automaticSpeech));if(!automaticSpeech){queuedSpeech=null;speechEpoch++;stopSpeech();}});
            auto.setAttribute('aria-pressed',String(automaticSpeech));head.append(auto);
        }
        if (session.status==='ACTIVE'||session.status==='PAUSED_SUPPORT') head.append(button(t('finish'),()=>{
                if (window.confirm(t('confirmFinish'))) finishSession(session);
        }));screen.append(head);
        if(session.status==='ACTIVE'&&!smallTalk&&session.focusSkills?.length){
            const focus=el('section','sp-focus');focus.append(el('strong','',t('practiceFocus')),
                el('p','',session.focusSkills.map(skillName).join(' · ')));screen.append(focus);
        }
        if(!smallTalk){const progress=el('div','sp-progress');const bar=el('span');bar.style.width=`${session.acceptedTurns/goal*100}%`;progress.append(bar);screen.append(progress);}
        const frame=el('section','sp-chat-frame');const chat=el('div','sp-chat');
        chat.tabIndex=0;chat.role='region';chat.setAttribute('aria-label',kk?'Әңгіме тарихы':'История разговора');chat.dataset.count=session.turns.length;
        addAgent(chat,session.openingText,session.firstQuestion,session);
        for (const turn of session.turns) {
            const node=el('article','sp-message sp-learner');node.dataset.speaker='learner';
            node.append(el('div','sp-message-label',t(turn.source==='voice'?'voiceSource':turn.source==='edited'?'editedSource':'learner')),
                el('p','',turn.disposition&&turn.disposition!=='NORMAL'?t('notStored'):(turn.text || t('cleared'))));
            if(!chatting)for (const note of session.observations.filter(o=>o.turnId===turn.id)) {
                node.append(noteDetails(session,note));
            }
            chat.append(node);addAgent(chat,turn.reactionText,turn.questionText,session,turn.id,
                !!turn.questionText||!!turn.reactionText&&turn.disposition==='NORMAL');
        }
        const jump=button(t('fresh'),()=>chat.scrollTo({top:chat.scrollHeight,behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'instant':'smooth'}));
        jump.className='sp-jump';jump.setAttribute('aria-label',t('fresh'));
        const update=()=>{jump.hidden=chat.scrollHeight-chat.clientHeight-chat.scrollTop<32;};
        frame.append(chat,jump);screen.append(frame);
        chat.addEventListener('scroll',update,{passive:true});observer=new ResizeObserver(update);observer.observe(chat);for(const node of chat.children)observer.observe(node);update();
        const composer=el('section','sp-compose');
        if(session.status==='ACTIVE') {
            // Пока ученик записывает или правит ответ, предложение закончить не отвлекает.
            if(chatting&&session.acceptedTurns>=PAUSE_AFTER&&!keepTalking.has(session.id)&&!recording&&!voice&&!typing){
                const pause=el('section','sp-pause');const choice=el('div','sp-actions');
                choice.append(button(t('pauseMore'),()=>{keepTalking.add(session.id);pause.remove();stage.classList.remove('sp-stage-small');}),button(t('pauseFinish'),()=>finishSession(session)));
                pause.append(el('strong','',t('pauseTitle')),el('p','',t('pauseText')),choice);composer.append(pause);
            }
            voiceControls(composer,session);
            const showText=!recording&&(!session.voiceAvailable||typing||voice?.transcript);
            composer.classList.toggle('sp-compose-editing',!!showText);
            const label=el('label','sp-field',t(voice?.transcript?'heard':smallTalk?'chatAnswer':'answer'));const input=el('textarea');input.id='sp-answer';input.maxLength=2000;input.value=draft;
            input.addEventListener('input',()=>{draft=input.value;});label.append(input);composer.append(label);
            label.hidden=!showText;
            const send=button(t(voice?.transcript?'confirmVoice':'send'),()=>run(async()=>{
                const text=input.value.trim();if(!text)return;
                stopSpeech();thinking=true;updateCharacter();
                if(session.providerMode==='LIVE')status.textContent=t('thinking');
                const path=`/sessions/${session.id}/turns`;
                const voiceAttemptId=voice?.transcript?.id||null;
                // При сетевой ошибке повторяем именно прежнее тело и ключ; 409 требует перечитать беседу.
                if(!pending || pending.path!==path || pending.text!==text || pending.body.voiceAttemptId!==voiceAttemptId)
                    pending={path,text,key:crypto.randomUUID(),body:{text,expectedVersion:session.version,voiceAttemptId}};
                try {
                    const updated=await request(path,'POST',pending.body,pending.key);pending=null;draft='';clearVoice();typing=false;renderSession(updated);
                    const latest=updated.turns.at(-1);if(latest)queueReplySpeech(updated,latest.id);
                } catch(failure) {
                    if(failure.status>=400&&failure.status<500){pending=null;current=await request('/sessions/'+session.id);renderSession(current);}
                    throw failure;
                }
            }),true);send.classList.add('sp-send');send.hidden=!showText;composer.append(send);
            if(smallTalk&&voice?.transcript){
                const label=el('label','sp-auto-send'),box=el('input');box.type='checkbox';box.id='sp-auto-send';box.checked=autoSend;
                box.addEventListener('change',()=>{autoSend=box.checked;try{localStorage.setItem('damulab-speaking-auto-send',autoSend?'on':'off');}catch{/* хранилище может быть запрещено */}});
                label.append(box,document.createTextNode(t('autoSend')));composer.append(label);
            }
            const actions=el('div','sp-actions');actions.append(button(t('hint'),()=>run(async()=>{
                const previousHelp=composer.querySelector('.sp-help');if(previousHelp){previousHelp.remove();return;}
                const updated=await request(`/sessions/${session.id}/help`,'POST',{expectedVersion:session.version});clearVoice();renderSession(updated);
                const help=el('div','sp-help',t('help'));session.scenario.hints.forEach(h=>help.append(el('p','',h)));screen.querySelector('.sp-compose').append(help);
            })));
            if(session.providerMode==='STUB'&&session.scenario.code==='weekend_story')actions.append(button(t('sample'),()=>run(async()=>{
                const updated=await request(`/sessions/${session.id}/help`,'POST',{expectedVersion:session.version});clearVoice();typing=true;draft='Yesterday I go to the cinema.';renderSession(updated);
            })));
            if(session.changeSuggested)actions.append(button(t('change'),()=>run(async()=>{
                await request(`/sessions/${session.id}/finish`,'POST',{expectedVersion:session.version});clearVoice();draft='';pending=null;location.hash='#catalog';
            })));
            composer.append(actions,el('p','sp-mode',t(chatting?'chatLive':session.providerMode==='LIVE'?'liveInfo':'demo')));
        } else {
            // У свободной беседы нет обязательной длины, поэтому «закончен раньше» к ней не относится.
            composer.append(el('h2','',smallTalk&&session.status==='ENDED'?t('ended'):sessionStatus(session.status)));
            if(session.status==='PAUSED_SUPPORT')composer.append(el('p','',t('supportNote')),link(t('choose'),'#catalog'));
            else if(session.summary)renderSummary(composer,session);
        }
        // Отсчёт начинается один раз для каждой записи: перерисовка экрана не отправит текст, который ребёнок уже правит.
        if(smallTalk&&autoSend&&voice?.transcript&&voice.fresh){voice.fresh=false;autoSendNow=()=>startCountdown(composer,composer.querySelector('.sp-send'),composer.querySelector('#sp-answer'));}
        screen.append(composer);stage.classList.toggle('sp-stage-small',!!composer.querySelector('.sp-pause')||composer.classList.contains('sp-compose-editing'));placeCharacter();
        // Высота истории окончательна только после добавления нижней панели, особенно на телефоне.
        chat.scrollTop=previous?(previous.bottom?chat.scrollHeight:previous.top):(session.turns.length?chat.scrollHeight:0);update();
    }
    async function renderHistory() {
        const [items,difficulties]=await Promise.all([request('/sessions'),request('/difficulties')]);
        clearScreen();screen.append(link(t('back'),'#catalog','sp-back'),el('h2','',t('history')));
        if(items.length)screen.append(button(t('deleteAll'),()=>{
            if(window.confirm(t('deleteAllConfirm')))run(async()=>{
                await request('/sessions','DELETE');clearVoice();clearSpeech();current=null;await renderHistory();
            });
        }));
        if(!items.length)screen.append(el('p','',t('empty')));
        for(const item of items){
            const card=el('article','sp-history');const text=el('div');
            text.append(el('h2','',item.title),el('small','',`${new Date(item.createdAt).toLocaleDateString(kk?'kk-KZ':'ru-RU')} · ${item.answerGoal?`${item.acceptedTurns}/${item.answerGoal}`:`${t('answers')}: ${item.acceptedTurns}`} · ${sessionStatus(item.status)}`));
            card.append(text,link(t('active'),'#session/'+item.id),button(t('delete'),()=>{
                if(window.confirm(t('deleteConfirm')))run(async()=>{await request('/sessions/'+item.id,'DELETE');await renderHistory();});
            }));screen.append(card);
        }
        const section=el('section','sp-difficulties');section.append(el('h2','',t('trouble')),el('p','',t('independentNote')));
        if(!difficulties.length)section.append(el('p','',t('none')));
        for(const item of difficulties)section.append(el('p','',`${skillName(item.skillCode)} · ${t(item.status)}. ${t('count')}: ${item.observations}`));
        screen.append(section);
    }
    async function route() {
        const [page,id]=(location.hash.slice(1)||'catalog').split('/');
        if(page==='session'&&id){renderSession(await request('/sessions/'+encodeURIComponent(id)));}
        else if(page==='setup')renderSetup(id);
        else if(page==='history')await renderHistory();
        else renderCatalog();
    }
    window.addEventListener('hashchange',()=>{
        // Уход не ждёт долгой генерации. Сервер сам проверит lease/версию, поздний ответ не меняет новую страницу.
        operation?.abort();operationEpoch++;busy=false;clearVoice();clearSpeech();draft='';pending=null;typing=false;run(route);
    });
    window.addEventListener('pagehide',()=>{
        operation?.abort();if(voice?.transcript&&!pending)draft='';clearVoice();clearSpeech();
    });
    document.addEventListener('visibilitychange',()=>{
        if(document.hidden){queuedSpeech=null;speechEpoch++;stopSpeech();}
        if(document.hidden)stopCountdown();
        if(document.hidden&&recording)cancelRecording(current,'interrupted');
        if(!document.hidden){needsSync=true;synchronizeSession();}
    });
    window.addEventListener('online',()=>{needsSync=true;synchronizeSession();});
    window.addEventListener('pageshow',event=>{if(event.persisted){needsSync=true;synchronizeSession();}});
    function updateViewport(){
        const height=window.visualViewport?.height||window.innerHeight;
        document.documentElement.style.setProperty('--sp-viewport-height',height+'px');
        document.documentElement.classList.toggle('sp-short-viewport',height<520);
    }
    window.visualViewport?.addEventListener('resize',updateViewport);window.addEventListener('resize',updateViewport);updateViewport();
    run(async()=>{status.textContent=t('loading');scenarios=await request('/scenarios');await route();});
})();
