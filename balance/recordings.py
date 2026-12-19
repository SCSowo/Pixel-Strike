"""Inspect a local Pixel Strike match without loading it all into memory."""
import gzip, json, sys
from pathlib import Path
from collections import Counter
from math import dist

def inspect(path):
    events, phases, frames = Counter(),Counter(),Counter()
    last, totals = {},Counter()
    end=None
    with gzip.open(path,'rt',encoding='utf8') as src:
        header=json.loads(next(src))
        if header.get('type')!='header' or header.get('version')!=1:
            raise ValueError('未知记录格式')
        for line in src:
            row=json.loads(line)
            kind=row['type']
            if kind=='end':
                end=row['skipped']
            elif kind=='frame':
                key=(row['player'],row['round'])
                phases[row['phase']]+=1
                frames[row['player']]+=1
                old=last.get(key)
                if old and old['tick']+1==row['tick'] and old['phase']==row['phase'] and row['phase']!='READY':
                    totals['samples']+=1
                    totals['turn']+=abs((row['yaw']-old['yaw']+180)%360-180)
                    totals['distance']+=dist(row['pos'],old['pos'])
                last[key]=row
            else:
                events[kind]+=1
    if end is None: raise ValueError('缺少结束标记')
    print(path.name, '地图槽',header['slot'],'单测' if header['solo'] else '对局',
          '完成回合', events['result'],'丢弃行',end)
    print('每名玩家帧数',dict(frames),'阶段',dict(phases),'事件',dict(events))
    if totals['samples']:
        print('交战阶段每 tick 平均位移 %.3f 格，水平转角 %.2f°' %
              (totals['distance']/totals['samples'],totals['turn']/totals['samples']))

if __name__=='__main__':
    local=Path(__file__).resolve().parents[1]/'gradle.local.properties'
    mods=next((line.split('=',1)[1] for line in local.read_text('utf-8-sig').splitlines()
               if line.startswith('serverModsDir=')), 'mods') if local.exists() else 'mods'
    root=Path(sys.argv[1]) if len(sys.argv)>1 else Path(mods).parent/'world/pixelstrike/records'
    files=[root] if root.is_file() else sorted(root.glob('*.jsonl.gz'))
    if not files: print('尚无记录',root)
    for path in files:
        try: inspect(path)
        except (OSError,EOFError,StopIteration,ValueError,KeyError) as e:
            print(path.name,'正在写入或数据不完整',e)
