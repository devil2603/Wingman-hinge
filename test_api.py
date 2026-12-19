from fastapi.testclient import TestClient
import main
import pytest
import httpx

@pytest.fixture(autouse=True)
def config(monkeypatch):
    monkeypatch.delenv('LLM_API_KEY', raising=False)
    monkeypatch.delenv('APP_TOKEN', raising=False)
    monkeypatch.delenv('LLM_BASE_URL', raising=False)

client = TestClient(main.app)

def test_health():
    assert client.get('/health').json() == {'status':'ok','mode':'demo'}

def test_profile():
    r=client.post('/suggest',json={'mode':'profile','text':'My simple pleasures: coffee'})
    assert r.status_code==200
    j=r.json();assert j['source']=='demo' and 'coffee' in j['best'] and len(j['alternatives'])==2

def test_chat_marathi():
    r=client.post('/suggest',json={'mode':'chat','text':'She: Kay kartoy?','language':'Marathi'})
    assert r.status_code==200 and 'kay' in r.json()['best']

@pytest.mark.parametrize('body',[{'mode':'chat','text':''},{'mode':'other','text':'hello'},{'mode':'profile','image_base64':'abc!'},{'mode':'chat','text':'x'*10001}])
def test_invalid(body):
    assert client.post('/suggest',json=body).status_code==422

def test_token(monkeypatch):
    monkeypatch.setenv('APP_TOKEN','test-only')
    body={'mode':'chat','text':'hello'}
    assert client.post('/suggest',json=body).status_code==401
    assert client.post('/suggest',json=body,headers={'Authorization':'Bearer test-only'}).status_code==200

def test_ai_contract(monkeypatch):
    monkeypatch.setenv('LLM_API_KEY','fake-test-key')
    class FakeClient:
        def __init__(self,**kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self,*args): pass
        async def post(self,url,headers,json):
            assert json['messages'][0]['role']=='system'
            assert 'coffee' in json['messages'][1]['content'][0]['text']
            assert json['messages'][1]['content'][1]['type']=='image_url'
            return httpx.Response(200,request=httpx.Request('POST',url),json={'choices':[{'message':{'content':'{"best":"Coffee or chai?","alternatives":["What is your order?","Favourite cafe?"],"tip":"Ask a question."}'}}]})
    monkeypatch.setattr(main.httpx,'AsyncClient',FakeClient)
    r=client.post('/suggest',json={'mode':'profile','text':'coffee','image_base64':'/9j/AA=='})
    assert r.status_code==200 and r.json()['source']=='ai'

def test_provider_failure(monkeypatch):
    monkeypatch.setenv('LLM_API_KEY','fake')
    class FakeClient:
        def __init__(self,**kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self,*args): pass
        async def post(self,*args,**kwargs): raise httpx.ConnectError('private upstream detail')
    monkeypatch.setattr(main.httpx,'AsyncClient',FakeClient)
    r=client.post('/suggest',json={'mode':'chat','text':'hi'})
    assert r.status_code==502 and 'private upstream' not in r.text

def test_rejection():
    r=client.post('/suggest',json={'mode':'chat','text':"I'm not interested"})
    assert r.status_code==200 and r.json()['best']=='Understood. Take care.'
