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
tag="v0.5.0"
notes=subprocess.check_output(["gh","release","view",tag,"--json","body","--jq",".body"],text=True).strip()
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
for name in ["LeafBooks-0.5.0.apk","libmobi-source.zip","SHA256SUMS.txt"]:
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
for name in ["LeafBooks-0.5.0.apk","libmobi-source.zip","SHA256SUMS.txt"]:
    url="https://gitee.com/van0917/leafbook/releases/download/"+tag+"/"+name
    response=requests.get(url,timeout=120)
    response.raise_for_status()
    expected=hashlib.sha256(pathlib.Path("dist",name).read_bytes()).hexdigest()
    actual=hashlib.sha256(response.content).hexdigest()
    if actual!=expected:
        raise RuntimeError("Public download checksum mismatch: "+name)
    print("Verified public download:",url,actual)
