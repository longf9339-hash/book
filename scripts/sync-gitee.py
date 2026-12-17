import os, subprocess, tempfile, pathlib, requests, time, hashlib
token=os.environ["GITEE_TOKEN"]
base="https://gitee.com/api/v5/repos/van0917/leafbook"
s=requests.Session()
s.headers["Authorization"]="Bearer "+token
def api(method,path="",**kw):
    r=s.request(method,base+path,timeout=(30,300),**kw)
    if not r.ok:
        raise RuntimeError(f"Gitee {method} {path}: HTTP {r.status_code}")
    return r.json() if r.content else None
repo=api("GET")
if repo.get("private"):
    raise RuntimeError("Gitee repository is private; enable public access first")
branch=repo.get("default_branch") or "main"
with tempfile.TemporaryDirectory() as tmp:
    ask=pathlib.Path(tmp)/"askpass"
    ask.write_text('#!/bin/sh\ncase "$1" in *Username*) echo van0917;; *) printf "%s\\n" "$GITEE_TOKEN";; esac\n')
    ask.chmod(0o700)
    env=dict(os.environ,GIT_ASKPASS=str(ask),GIT_TERMINAL_PROMPT="0")
    subprocess.run(["git","push","https://gitee.com/van0917/leafbook.git","HEAD:refs/heads/"+branch],env=env,check=True)
tag="v0.5.4"
# Store corresponding LGPL source on an immutable Git branch, not the attachment API.
archive=pathlib.Path("dist/libmobi-source.zip").read_bytes()
source_hash=hashlib.sha256(archive).hexdigest()[:12]
source_branch="corresponding-source-"+source_hash
remote="https://gitee.com/van0917/leafbook.git"
with tempfile.TemporaryDirectory() as tmp:
    root=pathlib.Path(tmp)
    ask=root/"askpass"
    ask.write_text('#!/bin/sh\ncase "$1" in *Username*) echo van0917;; *) printf "%s\\n" "$GITEE_TOKEN";; esac\n')
    ask.chmod(0o700)
    env=dict(os.environ,GIT_ASKPASS=str(ask),GIT_TERMINAL_PROMPT="0")
    work=root/"source"
    work.mkdir()
    def git(*args):
        subprocess.run(["git",*args],cwd=work,env=env,check=True)
    # Reuse a verified immutable source mirror when libmobi is unchanged.
    for candidate in ("corresponding-source-v0.5.0-"+source_hash,"corresponding-source-v0.5.1-"+source_hash,source_branch):
        status=subprocess.run(["git","ls-remote","--exit-code",remote,"refs/heads/"+candidate],cwd=work,env=env,stdout=subprocess.DEVNULL,timeout=60).returncode
        if status==0:
            source_branch=candidate
            break
        if status!=2:
            raise RuntimeError("Source branch lookup failed")
    exists=subprocess.run(["git","ls-remote","--exit-code",remote,"refs/heads/"+source_branch],cwd=work,env=env,stdout=subprocess.DEVNULL,timeout=60).returncode
    if exists==2:
        git("init","-b",source_branch)
        git("config","user.name","LeafBooks CI")
        git("config","user.email","ci@leafbooks.invalid")
        (work/"libmobi-source.zip").write_bytes(archive)
        git("add",".")
        git("commit","-m","Corresponding LGPL source "+tag)
        git("push",remote,"HEAD:refs/heads/"+source_branch)
    elif exists!=0:
        raise RuntimeError("Source branch lookup failed")
source_url="https://gitee.com/van0917/leafbook/raw/"+source_branch+"/libmobi-source.zip"
response=requests.get(source_url,timeout=(30,180))
response.raise_for_status()
if hashlib.sha256(response.content).digest()!=hashlib.sha256(archive).digest():
    raise RuntimeError("Corresponding source mirror checksum mismatch")
print("Verified corresponding source mirror",source_url)
notes=subprocess.check_output(["gh","release","view",tag,"--json","body","--jq",".body"],text=True).strip()+"\n\nLGPL 对应源码（Gitee）："+source_url
data={"tag_name":tag,"name":"LeafBooks "+tag,"body":notes,"target_commitish":branch,"prerelease":False}
r=s.get(base+"/releases/tags/"+tag,timeout=30)
if r.status_code==404 or (r.ok and (not r.content or r.json() is None)):
    release=api("POST","/releases",json=data)
elif r.ok:
    release=r.json()
    api("PATCH","/releases/"+str(release["id"]),json={k:v for k,v in data.items() if k!="target_commitish"})
else:
    raise RuntimeError("Release lookup HTTP "+str(r.status_code))
path="/releases/"+str(release["id"])+"/attach_files"
for name in ["LeafBooks-0.5.4.apk","SHA256SUMS.txt"]:
    url="https://gitee.com/van0917/leafbook/releases/download/"+tag+"/"+name
    expected=hashlib.sha256(pathlib.Path("dist",name).read_bytes()).hexdigest()
    for attempt in range(4):
        try:
            current=requests.get(url,timeout=(20,90))
            if current.ok and hashlib.sha256(current.content).hexdigest()==expected:
                print("Already verified",name)
                break
            assets=api("GET",path) or []
            for asset in assets:
                if (asset.get("name") or asset.get("filename"))==name:
                    api("DELETE",path+"/"+str(asset["id"]))
            with open("dist/"+name,"rb") as f:
                api("POST",path,files={"file":(name,f)},data={"access_token":token})
            print("Uploaded",name)
            break
        except (requests.RequestException,RuntimeError) as e:
            if attempt==3: raise RuntimeError("Upload failed: "+name) from None
            print("Retry",name,attempt+1,type(e).__name__)
            time.sleep(10*(attempt+1))
print("Gitee release:", "https://gitee.com/van0917/leafbook/releases/tag/"+tag)

# Verify public downloads without credentials.
import hashlib
for name in ["LeafBooks-0.5.4.apk","SHA256SUMS.txt"]:
    url="https://gitee.com/van0917/leafbook/releases/download/"+tag+"/"+name
    expected=hashlib.sha256(pathlib.Path("dist",name).read_bytes()).hexdigest()
    for attempt in range(6):
        try:
            response=requests.get(url,timeout=(20,120))
            response.raise_for_status()
            actual=hashlib.sha256(response.content).hexdigest()
            if actual!=expected:
                raise RuntimeError("Public download checksum mismatch: "+name)
            print("Verified public download:",url,actual)
            break
        except (requests.RequestException,RuntimeError):
            if attempt==5: raise
            time.sleep(10*(attempt+1))
