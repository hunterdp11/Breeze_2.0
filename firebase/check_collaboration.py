"""Exercise the merged rules against the local demo-breeze emulator only."""
import base64
import json
import time
import uuid
from urllib import request, error

root = "projects/demo-breeze/databases/(default)/documents"
base = "http://127.0.0.1:8789/v1/" + root
playlist = "collabPlaylists/" + uuid.uuid4().hex[:20]
opener = request.build_opener(request.ProxyHandler({}))


def token(uid):
    def encode(value):
        return base64.urlsafe_b64encode(json.dumps(value).encode()).decode().rstrip("=")
    now = int(time.time())
    return encode({"alg": "none"}) + "." + encode({
        "user_id": uid, "sub": uid, "aud": "demo-breeze",
        "iss": "https://securetoken.google.com/demo-breeze", "iat": now,
        "exp": now + 3600, "auth_time": now, "firebase": {"sign_in_provider": "anonymous" if uid == "guest" else "google.com"}
    }) + "."


def send(uid, path, body=None, allowed=True):
    headers = {"Content-Type": "application/json"}
    if uid:
        headers["Authorization"] = "Bearer " + token(uid)
    req = request.Request(base + path, json.dumps(body).encode() if body else None, headers)
    try:
        with opener.open(req, timeout=15) as res:
            data = json.load(res)
    except error.HTTPError as e:
        if allowed == 'missing' and e.code == 404:
            return
        if not allowed and e.code == 403:
            return
        raise AssertionError((uid, path, e.code, e.read()[:1000])) from e
    assert allowed is True, (uid, path, "expected permission denied")
    return data


def value(x):
    if x is None:
        return {"nullValue": None}
    if isinstance(x, bool):
        return {"booleanValue": x}
    if isinstance(x, str):
        return {"stringValue": x}
    if isinstance(x, list):
        return {"arrayValue": {"values": [value(v) for v in x]}}
    if isinstance(x, dict):
        return {"mapValue": {"fields": {k: value(v) for k, v in x.items()}}}
    return {"integerValue": str(x)}


def update(fields, path=playlist, create=False):
    write = {"update": {"name": root + "/" + path, "fields": {k: value(v) for k, v in fields.items()}}}
    if create:
        write["updateTransforms"] = [{"fieldPath": "createdAt", "setToServerValue": "REQUEST_TIME"}]
    else:
        write["updateMask"] = {"fieldPaths": list(fields)}
    return write


def commit(uid, *writes, allowed=True):
    send(uid, ":commit", {"writes": list(writes)}, allowed)


def invite(code, generation=0):
    return update({"generation": generation}, playlist + "/invites/" + code, True)


def join(uid, code, allowed):
    write = {"update": {"name": root + "/" + playlist, "fields": {
        "lastJoin": value(code), "names": value({uid: uid})}},
        "updateMask": {"fieldPaths": ["lastJoin", "names." + uid]},
        "updateTransforms": [{"fieldPath": "members", "appendMissingElements": {"values": [value(uid)]}}]}
    commit(uid, write, {"delete": root + "/" + playlist + "/invites/" + code}, allowed=allowed)


alice = "alice"
bob = "bob"
for path in ["users/alice", "users/alice/playlists/private"]:
    commit(alice, update({"name": "Private"}, path))
    send(alice, "/" + path)
    for outsider in [None, bob]:
        send(outsider, "/" + path, allowed=False)
        commit(outsider, update({"name": "Blocked"}, path), allowed=False)

def room_write(path, public, legacy=False, key="invite"):
    state = dict(songId=None, songTitle=None, songArtist=None, songArtUrl=None,
                 isPlaying=False, positionMs=0)
    payload = dict(hostId=alice, hostName="Test", isPublic=public, accessKey=None if public else key,
                   listeners=["Old name"] if legacy else [], state=state)
    if not legacy:
        payload["roomMembers"] = {}
    write = update(payload, path, True)
    write["updateTransforms"].append({"fieldPath":"state.updatedAt", "setToServerValue":"REQUEST_TIME"})
    return write


def query(uid, collection, condition=None, allowed=True):
    q = {"from":[{"collectionId":collection}]}
    if condition:
        q["where"] = condition
    return send(uid, ":runQuery", {"structuredQuery":q}, allowed)


def equal(field, v):
    return {"fieldFilter":{"field":{"fieldPath":field}, "op":"EQUAL", "value":value(v)}}


def membership(path, uid, key):
    w = update({"roomMembers":{uid:{"name":"Same name", "key":key}}}, path)
    w["updateMask"]["fieldPaths"] = ["roomMembers." + uid]
    return w


def delete(path):
    return {"delete":root + "/" + path}


def fixture(write):
    # Seed an old-format document using only the local emulator's test admin identity.
    assert base.startswith("http://127.0.0.1:8789/v1/projects/demo-breeze/")
    req = request.Request(base+":commit", json.dumps({"writes":[write]}).encode(),
                          {"Authorization":"Bearer owner", "Content-Type":"application/json"})
    with opener.open(req, timeout=15) as res:
        assert res.status == 200


public, private, legacy, blank, old_public = ["sync_rooms/" + uuid.uuid4().hex[:20] for _ in range(5)]
fixture(room_write(legacy, False, True))
fixture(room_write(blank, False, True, None))
fixture(room_write(old_public, True, True))
for uid in [None, "guest", bob]:
    commit(uid, room_write(private, False), allowed=False)
commit(alice, room_write(public, True))
commit(alice, room_write(private, False))
for uid in [None, "guest"]:
    send(uid, "/" + public, allowed=False)
    commit(uid, membership(private, uid or "guest", "invite"), allowed=False)
for uid in [alice, bob]:
    query(uid, "sync_rooms", allowed=False)
    lobby = {"compositeFilter":{"op":"OR","filters":[equal("isPublic",True),equal("hostId",uid)]}}
    result = query(uid, "sync_rooms", lobby)
    ids = {r["document"]["name"].split("/")[-1] for r in result if "document" in r}
    assert {public.split("/")[-1],old_public.split("/")[-1]} <= ids
    for path in [private,legacy,blank]:
        assert (path.split("/")[-1] in ids) == (uid == alice)
    query(uid,"sync_rooms",equal("hostId",uid))
query(bob,"sync_rooms",equal("hostId",alice),False)
commit(bob, membership(blank,bob,None), allowed=False)
for path in [public,old_public]:
    send(bob, "/"+path)
    commit(bob, membership(path,bob,None))
    commit(bob, membership(path,bob,"not-public"), allowed=False)
    commit(bob, delete(path), allowed=False)
for path in [private,legacy]:
    send(alice, "/"+path)
    send(bob, "/"+path, allowed=False)
    commit(bob, membership(path,bob,"wrong"), allowed=False)
    commit(bob, membership(path,"eve","invite"), allowed=False)
    commit(bob, membership(path,bob,"invite"))
    send(bob, "/"+path)
    commit("eve", membership(path,"eve","invite"))
    for patch in [{"hostId":bob},{"isPublic":True},{"accessKey":"new"},{"listeners":["untrusted"]},{"roomMembers":{}},
                  {"roomMembers":{bob:{"name":"Bad","key":"invite","extra":1}}}]:
        commit(bob, update(patch,path), allowed=False)
    playback = update({"state":dict(songId="track",songTitle="Title",songArtist="Artist",songArtUrl=None,
                                     positionMs=500,isPlaying=True)},path)
    playback["updateTransforms"] = [{"fieldPath":"state.updatedAt","setToServerValue":"REQUEST_TIME"}]
    commit(bob, playback, allowed=False)
    commit(alice, playback)
    for vibe in ("ORIGINAL", "LOFI", "SLOWED", "NIGHTCORE", "INVALID", 1):
        change = update({"state":dict(songId="track",songTitle="Title",songArtist="Artist",songArtUrl=None,
                                      positionMs=500,isPlaying=True,vibe=vibe)},path)
        change["updateTransforms"] = playback["updateTransforms"]
        commit(bob, change, allowed=False)
        commit(alice, change, allowed=vibe in ("ORIGINAL", "LOFI", "SLOWED", "NIGHTCORE"))
    commit(alice, playback)
    commit(bob,delete(path),allowed=False)
    leave = update({"roomMembers":{}},path)
    leave["updateMask"]["fieldPaths"] = ["roomMembers.eve"]
    commit(bob,leave,allowed=False)
    commit("eve",leave)
    send("eve","/"+path,allowed=False)
    send(bob,"/"+path)
    replacement = uuid.uuid4().hex
    rotation = update({"accessKey":replacement,"roomMembers":{},"listeners":[]},path)
    commit(bob,rotation,allowed=False)
    commit(alice,rotation)
    send(bob,"/"+path,allowed=False)
    commit(bob,membership(path,bob,"invite"),allowed=False)
    commit(bob,membership(path,bob,replacement))
    send(bob,"/"+path)
    commit(alice,delete(path))
commit(alice,update({"accessKey":uuid.uuid4().hex,"roomMembers":{},"listeners":[]},blank))
commit(bob,update({"name":"bad"},public+"/listeners/bob"),allowed=False)
print("Passed old and new room access, lobby queries, host playback, invite reset and leave checks")

for uid in [alice,"guest"]:
    code = "".join(__import__("secrets").choice("23456789ABCDEFGHJKLMNPQRSTUVWXYZ") for _ in range(6))
    path = "shared_playlists/" + code
    snapshot = dict(code=code,authorId=uid,authorName="Test",name="Mix",songCount=1,coverArt=None,songs=[{"id":"1"}])
    write = update(snapshot,path,True)
    send(None,"/"+path,allowed="missing")
    commit(None,write,allowed=False)
    commit(bob,write,allowed=False)
    commit(uid,update(dict(snapshot,songCount=2),path,True),allowed=False)
    commit(uid,write)
    for visitor in [None,bob,uid]:
        send(visitor,"/"+path)
        query(visitor,"shared_playlists",allowed=False)
        commit(visitor,update({"name":"Changed"},path),allowed=False)
    commit(bob,delete(path),allowed=False)
    commit(uid,delete(path))
old = "shared_playlists/legacy" + uuid.uuid4().hex
fixture(update({"name":"Old playlist","songs":[]},old,True))
send(None,"/"+old)
commit(bob,delete(old),allowed=False)
print("Passed user backups and existing and new share codes, guest creation, listing, overwrite and deletion")
invite1, invite2 = "a"*20, "b"*20
commit(alice, update(dict(owner=alice, members=[alice], names={alice: alice}, name="Sunday",
                          songs=[], generation=0, lastJoin=""), create=True))
send(alice, "/" + playlist)
send(None, "/" + playlist, allowed=False)
send(bob, "/" + playlist, allowed=False)
send(bob, ":runQuery", {"structuredQuery": {"from": [{"collectionId": "collabPlaylists"}]}}, False)
commit(bob, update({"songs": ["outside"]}), allowed=False)
commit(alice, invite(invite1))
send(bob, "/" + playlist + "/invites/" + invite1, allowed=False)
commit(bob, {"delete": root + "/" + playlist + "/invites/" + invite1}, allowed=False)
join("eve", "z"*20, False)
commit(bob, update({"members":[alice,bob], "names":{alice:alice,bob:bob}, "lastJoin":invite1}), allowed=False)
join(bob, invite1, True)
join("eve", invite1, False)
send(bob, "/" + playlist)
send(bob, ":runQuery", {"structuredQuery": {"from": [{"collectionId": "collabPlaylists"}],
     "where": {"fieldFilter": {"field": {"fieldPath": "members"}, "op": "ARRAY_CONTAINS", "value": value(bob)}}}})
commit(bob, update({"songs":[{"id":"track","title":"New"}]}))
commit(bob, update({"owner":bob}), allowed=False)
commit(bob, update({"members":[bob], "names":{bob:bob}}), allowed=False)
commit(bob, update({"names":{alice:"fake",bob:bob}}), allowed=False)
commit(bob, update({"songs":["too many"]*501}), allowed=False)
commit(bob, update({"generation":1}), allowed=False)
commit(bob, update({"songs":[], "members":[alice,bob,"eve"]}), allowed=False)
send(bob, "/users/alice", allowed=False)
commit(bob, update({"playlists":[]}, "users/alice"), allowed=False)
commit(bob, update({"name":"changed"}), allowed=False)
commit(bob, invite(invite2), allowed=False)
commit(bob, {"delete": root + "/" + playlist}, allowed=False)
commit(alice, update({"name":"Weekend"}))
commit(alice, invite(invite2))
commit(alice, update({"generation":1}))
join("eve", invite2, False)
remove = update({"members":[alice], "names":{alice:alice}})
commit(alice, remove)
send(bob, "/" + playlist, allowed=False)
commit(bob, update({"songs":[]}), allowed=False)
commit(alice, invite("c"*20, 1))
join(bob, "c"*20, True)
commit(bob, remove)
send(bob, "/" + playlist, allowed=False)
commit(alice, {"delete":root + "/" + playlist})
print("Passed collaboration access, query, invite consumption, edits, revocation, leave and delete")
