"""Run from repository root with .tools/bench and .tools/metrics installed."""
import sys,os,time,itertools,pathlib
sys.path[:0]=['.tools/bench','.tools/metrics']
import numpy as np, cv2, yaml,psutil
from PIL import Image,ImageFont,ImageDraw
from rapidfuzz.distance import Levenshtein as L
from pathlib import Path
p=Path('.tools')
cv2.setNumThreads(1)
def examples():
    lines=['Глава 4. Отражение света','В ясный день лучи проходят через стекло.',
           'На экране возникает чёткое изображение.','Угол падения равен углу отражения.',
           'Измерьте расстояние до центра линзы.','Запишите результаты в таблицу 12.',
           'Длина волны составляет 550 нм.','Проверьте расчёт ещё раз.']
    other=['File Converter 2.0','Параметры подключения','Wireless network 5 GHz','Доступно 12 из 32 ГБ',
           'Сохранить в Downloads','Update available','Резервная копия от 15 декабря','Закрыть окно']
    for i,name in enumerate(['book','ui','tiny','angle','shadow','perspective','columns','dark','receipt','blur']):
        size=[37,30,17,33,34,32,20,29,25,30][i]
        bg=24 if i==7 else 249
        img=Image.new('L',(1000,620),bg)
        draw=ImageDraw.Draw(img)
        font=ImageFont.truetype('C:/Windows/Fonts/'+('times' if i in (0,3,5) else 'segoeui')+'.ttf',size)
        strings=other if i in (1,2,6,7,9) else lines
        if i==8: strings=['Заказ № 814','Дата 12.04.2026','Бумага А4     340 руб.','Карандаши     180 руб.','Итого     520 руб.','Оплачено картой','Спасибо за покупку!']
        for j,s in enumerate(strings):
            x,y=(40+j//4*470,50+j%4*72) if i==6 else (46,30+j*68)
            draw.text((x,y),s,font=font,fill=230 if i==7 else 22)
        a=np.array(img)
        if i==3:a=cv2.warpAffine(a,cv2.getRotationMatrix2D((500,310),6,1),(1000,620),borderValue=249)
        if i==5:a=cv2.warpPerspective(a,cv2.getPerspectiveTransform(np.float32([[0,0],[1000,0],[0,620],[1000,620]]),np.float32([[115,35],[945,0],[0,605],[990,565]])),(1000,620),borderValue=190)
        if i in (4,5,9):
            a=np.clip(a*(.43+.56*np.linspace(0,1,1000))+np.random.default_rng(i).normal(0,5,a.shape),0,255).astype('uint8')
            a=cv2.GaussianBlur(a,(5,5),1.25 if i==9 else .65)
            a=cv2.imdecode(cv2.imencode('.jpg',a,[1,52])[1],0)
        cv2.imwrite(str(p/(name+'.png')),a)
        yield name,a,' '.join(' '.join(strings).split())

mode=sys.argv[1]
if mode=='android':
    refs={name:ref for name,_,ref in examples()}
    results={}
    for line in (p/'corpus.log').read_text(encoding='utf-8').splitlines():
        if 'Corpus' not in line or '|' not in line:continue
        engine,name,ms,kb,hyp=line.split('Corpus',1)[1].split(':',1)[1].strip().split('|',4)
        ref=refs[name]
        results[engine,name]=[L.distance(ref,hyp),len(ref),L.distance(ref.split(),hyp.split()),len(ref.split()),int(ms),int(kb)]
    for engine in ('Paddle','fast'):
        values=np.array([results[engine,name] for name in refs])
        for name,v in zip(refs,values):print(engine,name,*v)
        a,b,c,d,ms,_=values.sum(axis=0)
        print(engine,a/b,c/d,ms/len(refs),values[:,5].max()/1024)
    sys.exit()
if mode in ('fast','best'):
    import tesserocr as t
    api=t.PyTessBaseAPI(path='app/src/main/assets' if mode=='fast' else '.tools/bench',lang='rus+eng')
    def read(a):
        api.SetImage(Image.fromarray(a))
        s=api.GetUTF8Text()
        api.Clear()
        return s
else:
    import onnxruntime as rt
    opts=rt.SessionOptions()
    opts.log_severity_level=3
    opts.intra_op_num_threads=2
    model=mode+'_PP-OCRv5_mobile_rec'
    chars=['']+yaml.safe_load((p/(model+'.yml')).read_text(encoding='utf8'))['PostProcess']['character_dict']+[' ']
    (p/(mode+'.txt')).write_text('\n'.join(chars[1:-1]),encoding='utf8')
    det,rec=[rt.InferenceSession(str(p/(m+'.onnx')),opts) for m in ['PP-OCRv5_mobile_det',model]]
    def run(net,x):
        return net.run(None,{net.get_inputs()[0].name:x.astype('float32').transpose(2,0,1)[None]})[0][0]
    def read(a):
        rgb=cv2.cvtColor(a,cv2.COLOR_GRAY2BGR)
        mask=run(det,(cv2.resize(rgb,(992,608))/255-[.485,.456,.406])/[.229,.224,.225])[0]
        boxes=[]
        for c in cv2.findContours((mask>.3).astype('uint8'),cv2.RETR_EXTERNAL,cv2.CHAIN_APPROX_SIMPLE)[0]:
            x,y,w,h=cv2.boundingRect(c)
            if w<5 or h<4:continue
            (cx,cy),(rw,rh),theta=cv2.minAreaRect(c)
            if rw<rh:theta-=90;rw,rh=rh,rw
            if abs(theta)>20:theta=0;rw,rh=w,h
            k=int(min(w,h)*.69)
            crop=rgb[max(0,round(y*620/608)-k):round((y+h)*620/608)+k,max(0,round(x*1000/992)-k):round((x+w)*1000/992)+k]
            if abs(theta)>0.8:
                cw,ch=int(rw+rh*1.6),int(rh*2.35)
                mat=cv2.getRotationMatrix2D((cx*1000/992,cy*620/608),theta,1)
                mat[:,2]+=[cw/2-cx*1000/992,ch/2-cy*620/608]
                crop=cv2.warpAffine(rgb,mat,(cw,ch),borderMode=cv2.BORDER_REPLICATE)
            z=run(rec,cv2.resize(crop,(min(1800,max(32,round(48*crop.shape[1]/crop.shape[0]))),48))/127.5-1)
            assert z.shape[1]==len(chars),(z.shape,len(chars))
            boxes.append((y,x,''.join(chars[j] for j,_ in itertools.groupby(z.argmax(1)) if j)))
        cols=len(boxes)>=6 and all(x<420 or x>460 for y,x,s in boxes) and sum(x>460 for y,x,s in boxes)>=3
        return ' '.join(s for _,_,s in sorted(boxes,key=lambda b:(cols and b[1]>460,b[0],b[1])))
tot=np.zeros(5)
for name,a,ref in examples():
    start=time.perf_counter()
    hyp=' '.join(read(a).split())
    row=[L.distance(ref,hyp),len(ref),L.distance(ref.split(),hyp.split()),len(ref.split()),round(1000*(time.perf_counter()-start))]
    print(name,*row,flush=True)
    tot+=row
print(mode,tot,tot[0]/tot[1],tot[2]/tot[3],psutil.Process().memory_info().peak_wset/1048576)
