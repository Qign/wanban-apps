"""Maintain app-news.json after a version is published; never touch WBA or index metadata."""
import argparse,datetime,json
from pathlib import Path
from source_catalog import source_path, sync, APP_NEWS

def update(feed,index,app_id,summary,published_at):
    stamp=datetime.datetime.strptime(published_at,'%Y-%m-%dT%H:%M:%SZ').replace(tzinfo=datetime.timezone.utc)
    if stamp>datetime.datetime.now(datetime.timezone.utc):raise ValueError('Publication time cannot be in the future')
    if not summary.strip() or len(summary)>200:raise ValueError('Summary must contain 1-200 characters')
    app=next((row for row in index['items'] if row['id']==app_id),None)
    if not app:raise ValueError('App must already be in the published index')
    old=next((row for row in feed.get('items',[]) if row['id']==app_id),None)
    if old and old['version']==app['version']:
        published_at=old['publishedAt'] # Editing copy must not reset the 30-day window.
    row={'id':app_id,'version':app['version'],'publishedAt':published_at,'summary':summary.strip()}
    items=[item for item in feed.get('items',[]) if item['id']!=app_id]+[row]
    items.sort(key=lambda item:item['publishedAt'],reverse=True)
    return {'schemaVersion':1,'items':items}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--id',required=True);parser.add_argument('--summary',required=True)
    parser.add_argument('--published-at',required=True,help='Actual publication time in UTC: YYYY-MM-DDTHH:MM:SSZ')
    parser.add_argument('--repo',type=Path,default=Path(__file__).resolve().parents[1])
    args=parser.parse_args();path=source_path(args.repo, 'app-news.json')
    if (args.repo/'app-news.json').exists() and not path.exists():
        raise ValueError('Missing sources/apps/news.json; finish source migration first')
    if path.exists() and sync(args.repo, only=[APP_NEWS], check=True):
        raise ValueError('News outlets differ; review sources/apps/news.json and regenerate outlets')
    feed=json.loads(path.read_text(encoding='utf-8')) if path.exists() else {'schemaVersion':1,'items':[]}
    index=json.loads(source_path(args.repo, 'index.json').read_text(encoding='utf-8'))
    result=update(feed,index,args.id,args.summary,args.published_at)
    path.write_text(json.dumps(result,ensure_ascii=False,indent=2)+chr(10),encoding='utf-8')
    sync(args.repo, only=[APP_NEWS])
    print('Updated sources/apps/news.json and legacy app-news.json; verify publication before pushing.')
if __name__=='__main__':main()
