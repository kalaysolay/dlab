package kz.damulab.speaking;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Внешний диалог и озвучка закрыты по умолчанию. Выбор LLM берётся из общей админки, ключи здесь не дублируются. */
@Component
@ConfigurationProperties(prefix="damulab.speaking.cloud")
public class SpeakingCloudProperties {
    private boolean enabled;
    private boolean speechEnabled;
    private boolean parallelDialogue=true;
    private String speechModel="aura-2-cordelia-en";
    private String deepgramKey="";
    private String deepgramUrl="https://api.deepgram.com";
    public boolean isEnabled(){return enabled;}
    public void setEnabled(boolean value){enabled=value;}
    /** Ответ готовится одновременно с проверкой реплики. false возвращает строгую очередь: медленнее, но без лишних вызовов. */
    public boolean isParallelDialogue(){return parallelDialogue;}
    public void setParallelDialogue(boolean value){parallelDialogue=value;}
    public boolean isSpeechEnabled(){return speechEnabled;}
    public void setSpeechEnabled(boolean value){speechEnabled=value;}
    /** Озвучка идёт через Deepgram. Чужое имя модели (например, старое OpenAI из .env) просто выключает звук. */
    public boolean isSpeechConfigured(){return speechEnabled&&deepgramKey!=null&&!deepgramKey.isBlank()
            &&speechModel!=null&&speechModel.matches("aura-2-[a-z]+-en");}
    public String getSpeechModel(){return speechModel;}
    public void setSpeechModel(String value){speechModel=value;}
    public String getDeepgramKey(){return deepgramKey;}
    public void setDeepgramKey(String value){deepgramKey=value;}
    public String getDeepgramUrl(){return deepgramUrl;}
    public void setDeepgramUrl(String value){deepgramUrl=value;}
}
