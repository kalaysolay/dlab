/* Рисованный собеседник разговорника: снежный барс. Только вид: не обращается к серверу и не управляет звуком. */
(() => {
    'use strict';
    const PREFIX='spc-';
    // Рисунок задан кодом, а не файлом: каждая часть двигается отдельно, текста от пользователя здесь нет.
    const F='#e6e8f1',S='#c3c8dc',D='#4b4a66';
    const ring=(x,y,r,a=0)=>`<path transform="translate(${x} ${y}) rotate(${a})" d="M${-r} ${r*.3}Q${-r} ${-r} 0 ${-r*.8}Q${r} ${-r*.8} ${r} ${r*.3}" fill="none" stroke="${D}" stroke-width="${r*.62}" stroke-linecap="round"/>`;
    const ear=s=>`<g id="spc-ear${s<0?'L':'R'}"><circle cx="${200+s*86}" cy="92" r="35" fill="${D}"/><circle cx="${200+s*84}" cy="95" r="29" fill="${F}"/><circle cx="${200+s*82}" cy="101" r="18" fill="#f3b0b4"/></g>`;
    const eye=(n,x)=>`<g transform="translate(${x} 166)"><g id="spc-lid${n}"><ellipse rx="25" ry="28" fill="#fff"/><ellipse rx="25" ry="28" fill="none" stroke="${D}" stroke-width="5"/><g id="spc-pup${n}"><circle r="19" fill="#2aa7b8"/><circle r="12" fill="#15122e"/><circle cx="-6" cy="-8" r="6" fill="#fff"/><circle cx="6" cy="7" r="2.6" fill="#fff"/></g></g><path id="spc-arc${n}" d="M-24 6Q0 -26 24 6" fill="none" stroke="${D}" stroke-width="8" stroke-linecap="round" opacity="0"/><path id="spc-brow${n}" d="M-17 -39Q0 -48 17 -39" fill="none" stroke="${D}" stroke-width="7" stroke-linecap="round"/></g>`;
    const cup=s=>{const x=200+s*121;return `<g><circle id="spc-wave${s<0?'L':'R'}" cx="${x}" cy="172" r="34" fill="none" stroke="#ffc53d" stroke-width="5" opacity="0"/><rect x="${x-19}" y="135" width="38" height="74" rx="19" fill="#372fb0"/><rect x="${x-(s<0?19:7)}" y="135" width="26" height="74" rx="13" fill="#5b52f0"/><rect x="${x-(s<0?13:-3)}" y="150" width="9" height="34" rx="4.5" fill="#ffc53d"/></g>`};
    const ART=`<defs><linearGradient id="spc-sky" x1="0" y1="0" x2="0" y2="1"><stop stop-color="#7cc4ff"/><stop offset="1" stop-color="#ffe6b8"/></linearGradient>
<clipPath id="spc-ch"><path id="spc-hd" d="M200 66C272 66 318 112 320 170C334 186 330 206 316 214C300 256 252 274 200 274C148 274 100 256 84 214C70 206 66 186 80 170C82 112 128 66 200 66Z"/></clipPath><clipPath id="spc-cb"><path d="M200 246C262 246 304 300 312 420L88 420C96 300 138 246 200 246Z"/></clipPath><clipPath id="spc-cm"><path id="spc-mc"/></clipPath></defs>
<rect x="-900" y="-300" width="2200" height="900" fill="url(#spc-sky)"/><circle cx="318" cy="70" r="30" fill="#fff3c4"/><g id="spc-land">
<path d="M-300 330L-120 190L-40 250L40 130L112 226L160 180L250 280L330 150L420 260L520 180L700 330V500H-300Z" fill="#8fb1e6"/><path d="M40 130L74 176L52 170L38 190L22 158ZM330 150L364 192L340 184L322 204L306 184ZM160 180L180 202L160 204L143 197Z" fill="#fff"/>
<path d="M-300 350Q-100 270 60 330T400 310T700 340V500H-300Z" fill="#5a83cf"/><path d="M-300 392Q0 330 220 366T700 360V520H-300Z" fill="#f4f8ff"/>
</g><use href="#spc-land" transform="translate(1400) scale(-1 1)"/><use href="#spc-land" transform="translate(-600) scale(-1 1)"/><ellipse cx="205" cy="396" rx="150" ry="16" fill="#bccdf0"/>
<g id="spc-tail"><path d="M290 372C370 380 396 320 360 262C348 240 366 222 378 232" fill="none" stroke="${D}" stroke-width="48" stroke-linecap="round"/><path d="M290 372C370 380 396 320 360 262C348 240 366 222 378 232" fill="none" stroke="${F}" stroke-width="41" stroke-linecap="round"/><path d="M358 352l24 20M368 312l30-3M346 268l36-16" stroke="${D}" stroke-width="11" stroke-linecap="round"/><path d="M362 226l20 8" stroke="${D}" stroke-width="34" stroke-linecap="round"/></g>
<g id="spc-body"><g clip-path="url(#spc-cb)"><rect x="60" y="230" width="280" height="200" fill="${F}"/><path d="M250 230C310 290 300 380 290 430H340V230Z" fill="${S}"/><ellipse cx="196" cy="360" rx="58" ry="86" fill="#fff"/>${ring(118,356,13,-20)+ring(130,392,12,10)+ring(284,352,13,20)+ring(272,392,12)+ring(134,318,11,-30)+ring(270,316,11,30)}</g>
<path d="M126 268Q200 322 274 268L282 292Q200 350 118 292Z" fill="#4f46e5"/><path d="M118 286L118 292Q200 350 282 292L280 285Q200 340 118 286Z" fill="#372fb0"/><g fill="none" stroke="#ffc53d" stroke-width="4" stroke-linecap="round"><path d="M148 296q8 -10 14 0q-2 9 -9 5M182 311q8 -10 14 0q-2 9 -9 5M234 300q-8 -10 -14 2q2 9 9 5"/></g></g>
<g id="spc-head"><path d="M79 172C74 74 134 34 200 34S326 74 321 172" fill="none" stroke="#372fb0" stroke-width="15"/><path d="M84 140C90 74 140 38 200 38" fill="none" stroke="#7a72ff" stroke-width="6" stroke-linecap="round"/>${ear(-1)+ear(1)}
<g clip-path="url(#spc-ch)"><rect x="60" y="50" width="280" height="240" fill="${F}"/><path d="M290 60C330 180 280 262 150 278H340V60Z" fill="${S}"/><path d="M200 70v30M176 74l5 26M224 74l-5 26" stroke="${D}" stroke-width="9" stroke-linecap="round"/>${ring(146,102,9,-20)+ring(254,102,9,20)}<ellipse cx="200" cy="236" rx="66" ry="44" fill="#fff"/><ellipse id="spc-ckL" cx="118" cy="212" rx="20" ry="12" fill="#f3b0b4" opacity=".7"/><ellipse id="spc-ckR" cx="282" cy="212" rx="20" ry="12" fill="#f3b0b4" opacity=".7"/></g>
${eye('L',150)+eye('R',250)}
<path id="spc-jaw" fill="#3a1230"/><g clip-path="url(#spc-cm)"><ellipse id="spc-tong" cx="200" rx="20" ry="13" fill="#f0707f"/><path id="spc-fang" d="M186 220l5 11l5-11ZM204 220l5 11l5-11Z" fill="#fff"/></g><path id="spc-lip" fill="none" stroke="${D}" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/>
<path d="M184 197Q200 189 216 197Q213 212 200 215Q187 212 184 197Z" fill="#d9687a"/><path d="M190 198q5-4 11-3" stroke="#fff" stroke-width="3" stroke-linecap="round" fill="none"/>
<path d="M118 226l-40-8M120 238l-38 6M282 226l40-8M280 238l38 6" stroke="#fff" stroke-width="3" stroke-linecap="round"/>${cup(-1)+cup(1)}</g>
${['L','R'].map(n=>`<g id="spc-arm${n}"><path class="o" fill="none" stroke="${D}" stroke-width="47" stroke-linecap="round"/><path class="i" fill="none" stroke="${n=='L'?F:'#d6daea'}" stroke-width="40" stroke-linecap="round"/><g class="p"><circle r="27" fill="${D}"/><circle r="23.5" fill="#fff"/><path d="M-8 -20v10M8 -20v10" stroke="${D}" stroke-width="4" stroke-linecap="round"/></g></g>`).join('')}`;
    // Поза: a наклон головы, y сдвиг, ear уши, px/py взгляд, br брови, sm улыбка, l*/r* лапы, hap глаза-дуги, w волна у наушников, tail хвост.
    const POSES={
        idle:{a:0,y:0,ear:0,px:0,py:2,br:0,sm:.6,lx:140,ly:372,rx:260,ry:372,hap:0,w:0,tail:1},
        listen:{a:7,y:-3,ear:9,px:0,py:0,br:-5,sm:.45,lx:140,ly:372,rx:336,ry:204,hap:0,w:1,tail:.5},
        think:{a:-6,y:0,ear:-3,px:6,py:-9,br:-7,sm:.1,lx:140,ly:372,rx:238,ry:278,hap:0,w:0,tail:1.6},
        talk:{a:0,y:-2,ear:3,px:0,py:0,br:-2,sm:.7,lx:122,ly:338,rx:278,ry:338,hap:0,w:0,tail:1.2},
        happy:{a:0,y:-6,ear:6,px:0,py:0,br:-5,sm:1,lx:62,ly:236,rx:338,ry:236,hap:1,w:0,tail:2.4},
        near:{a:4,y:4,ear:-9,px:0,py:3,br:2,sm:.25,lx:176,ly:338,rx:224,ry:338,hap:0,w:0,tail:0}
    };
    const FRAME_SECONDS=.03;

    /**
     * Готовая дорожка рта: громкость и «яркость» каждых 30 мс. Звук разбирается отдельно от плеера.
     * Подключать сам плеер к WebAudio нельзя: приостановленный браузером контекст оставил бы ребёнка без голоса.
     */
    async function mouthTrack(blob) {
        const Offline=window.OfflineAudioContext||window.webkitOfflineAudioContext;
        const context=new Offline(1,1,22050),bytes=await blob.arrayBuffer();
        const buffer=await new Promise((resolve,reject)=>{const result=context.decodeAudioData(bytes,resolve,reject);result?.catch?.(reject);});
        const samples=buffer.getChannelData(0),size=Math.round(buffer.sampleRate*FRAME_SECONDS),frames=[];
        let loudest=0;
        for(let start=0;start<samples.length;start+=size){
            const end=Math.min(samples.length,start+size);let energy=0,crossings=0;
            for(let i=start;i<end;i++){energy+=samples[i]**2;if(i>start&&samples[i]*samples[i-1]<0)crossings++;}
            const volume=Math.sqrt(energy/(end-start));loudest=Math.max(loudest,volume);
            frames.push({v:volume,h:Math.min(1,crossings/(end-start)/.25)});
        }
        for(const frame of frames)frame.v=loudest?Math.max(0,frame.v/loudest-.08):0;
        return frames;
    }

    function create(player) {
        const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');
        svg.setAttribute('viewBox','0 24 400 300');svg.setAttribute('preserveAspectRatio','xMidYMid meet');
        // Состояние словами сообщает строка статуса, рисунок для чтения с экрана лишний.
        svg.setAttribute('aria-hidden','true');svg.innerHTML=ART;
        const parts=new Map();
        const part=id=>{if(!parts.has(id))parts.set(id,svg.querySelector('#'+PREFIX+id));return parts.get(id);};
        const set=(id,name,value)=>part(id).setAttribute(name,value);
        const calm=matchMedia('(prefers-reduced-motion: reduce)');
        const now={...POSES.idle};
        let mode='idle',track=null,open=0,wide=0,blink=0,nextBlink=1500,last=0,frame=0;
        function sound() {
            if(mode!=='talk'||player.paused||player.ended)return {v:0,h:0};
            if(calm.matches)return {v:.35,h:0};
            // Без дорожки (запись не разобралась) рот двигается ровно, но не остаётся закрытым.
            if(!track)return {v:.25+.25*Math.sin(player.currentTime*14),h:0};
            return track[Math.floor(player.currentTime/FRAME_SECONDS)]||{v:0,h:0};
        }
        function draw(T){
         const p=POSES[mode],still=calm.matches,dt=Math.min(60,T-last);last=T;const k=still?1:1-Math.exp(-dt/110);
         for(const n in p)if(typeof p[n]==='number')now[n]+=(p[n]-now[n])*k;
         const o=now,s=T/1000,m=still||mode==='near'?0:1,b=Math.sin(s*1.9)*m;
         const L=sound();open+=(L.v-open)*(still?1:L.v>open?.55:.3);wide+=(L.h-wide)*(still?1:.3);
         if(T>nextBlink&&!still){blink=1;nextBlink=T+1800+Math.random()*3200}blink=still?0:Math.max(0,blink-dt/150);
         const nod=mode==='talk'?Math.sin(s*3.1)*2.2*m+open*-3:mode==='think'?Math.sin(s*1.2)*2*m:Math.sin(s*.8)*1.2*m;
         const hop=mode==='happy'?-Math.abs(Math.sin(s*5))*9*m:0;
         set('head','transform',`translate(0 ${o.y+b*1.6+hop}) rotate(${o.a+nod} 200 262)`);set('body','transform',`translate(0 ${b*.8+hop*.6})`);
         set('tail','transform',`rotate(${Math.sin(s*1.3*(1+o.tail*.5))*5*o.tail*m} 300 380)`);
         set('earL','transform',`rotate(${-o.ear} 120 120)`);set('earR','transform',`rotate(${o.ear} 280 120)`);
         const gaze=mode==='idle'&&s%7>5.4?8:0,e=Math.max(.06,1-Math.sin(blink*Math.PI)*1.0)*(1-o.hap);
         for(const n of 'LR'){set('lid'+n,'transform',`scale(1 ${Math.max(.04,e)})`);set('lid'+n,'opacity',o.hap>.6?0:1);set('arc'+n,'opacity',o.hap>.6?1:0);set('pup'+n,'transform',`translate(${o.px} ${o.py+gaze*m})`);set('brow'+n,'transform',`translate(0 ${o.br-open*3}) rotate(${(n==='L'?-1:1)*(mode==='near'?9:0)})`);
          const w=(s*.9+(n==='R'?.5:0))%1;set('wave'+n,'r',30+w*30*m);set('wave'+n,'opacity',o.w*(m?1-w:.8))}
         const hg=o.hap*13,h=Math.max(open*27,hg),w=20+o.sm*9+wide*9-open*5,y=226,c=y-o.sm*5;
         const lower=`Q${200+w*.72} ${y+h*1.35+3} 200 ${y+h*1.35+4}Q${200-w*.72} ${y+h*1.35+3} ${200-w} ${c}`,upper=`M${200-w} ${c}Q${200-w*.45} ${y+7} 200 ${y-3}Q${200+w*.45} ${y+7} ${200+w} ${c}`;
         const big=h>1.5;set('jaw','d',big?upper+lower+'Z':'');set('mc','d',big?upper+lower+'Z':'M0 0');set('lip','d',big?upper+lower+'M200 '+(y-3)+'V214':upper+'M200 '+(y-3)+'V214');set('tong','cy',y+h*1.35+3);set('fang','transform',`translate(0 ${y-221})`);
         for(const n of ['L','R']){const q=n==='L',sx=q?128:272,sy=314,wob=mode==='talk'?Math.sin(s*2.3+(q?0:1.7))*7*m:mode==='happy'?Math.sin(s*8)*9*m:0,hx=(q?o.lx:o.rx)+(mode==='happy'?wob:0),hy=(q?o.ly:o.ry)+(mode==='talk'?wob:0)+hop*.6,
          ex=(sx+hx)/2+(q?-1:1)*(Math.hypot(hx-sx,hy-sy)<75?34:12),ey=Math.max(sy,hy)+(hy<sy?14:-14),d=`M${sx} ${sy}Q${ex} ${ey} ${hx} ${hy}`,g=part('arm'+n);
          g.querySelector('.o').setAttribute('d',d);g.querySelector('.i').setAttribute('d',d);g.querySelector('.p').setAttribute('transform',`translate(${hx} ${hy}) rotate(${hy<290?0:180})`)}
        }
        // Кадры идут, только пока барс на экране; при отключённых анимациях рисуем одну позу.
        function loop(time) {
            frame=0;if(!svg.isConnected||document.hidden)return;
            draw(time);if(!calm.matches)frame=requestAnimationFrame(loop);
        }
        function wake(){if(!frame)frame=requestAnimationFrame(loop);}
        document.addEventListener('visibilitychange',wake);
        for(const name of ['playing','pause','ended'])player.addEventListener(name,wake);
        return {
            element:svg,
            setMode(value){mode=value;wake();},
            setTrack(value){track=value;},
            get mode(){return mode;},
            get mouth(){return open;}
        };
    }
    window.SpeakingCharacter={create,mouthTrack};
})();
