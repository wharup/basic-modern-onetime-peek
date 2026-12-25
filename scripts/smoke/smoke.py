"""실행 중인 서버의 API 전체 흐름을 순서대로 한 번씩 호출해 확인하는 스크립트이다.

자동 테스트는 MockMvc와 주입한 인증 정보를 쓴다. 이 스크립트는 실제 HTTP와 JWT 로그인, 서버가 시작할 때
저장하는 기본 데이터로 흐름이 이어지는지 확인한다. 기대하는 응답은 API 정의서를 기준으로 한다.

실행 방법
  1. 서버를 새로 시작한다. 기본 데이터만 있는 상태여야 하므로 실행할 때마다 다시 시작한다.
         ./gradlew bootJar
         java -jar build/libs/<이름>.jar --server.port=18089
  2. 파이썬 3.11 이상으로 실행한다. 표준 라이브러리만 쓴다.
         LMS_BASE_URL=http://localhost:18089/api/v1 python scripts/smoke/smoke.py
     첫 번째 인자로 application.yml의 경로를 지정할 수 있다. 생략하면 이 프로젝트의 파일을 읽는다.

환경 변수
  LMS_BASE_URL       API의 기본 주소. 생략하면 http://localhost:8080/api/v1이다.
  APP_SEED_PASSWORD  기본 계정의 비밀번호. 서버를 이 환경 변수로 실행했을 때만 같은 값을 지정한다.
                     생략하면 application.yml의 app.seed.password에 있는 기본값을 읽는다.
  LMS_SMOKE_BATCH    1이면 배치 두 가지(시험 만료 자동 제출, 수강 기간 만료)도 확인한다.
                     서버를 시작할 때 다음 인자로 실행 간격을 줄여야 한다.
                         --app.job.exam-expiry-delay-ms=20000 "--app.job.enrollment-expiry-cron=*/5 * * * * *"

끝에 구간별 통과 수와 실패한 확인의 이름을 출력하고, 실패가 있으면 1로 종료한다.
"""
import datetime
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

sys.stdout.reconfigure(encoding="utf-8")
BASE = os.environ.get("LMS_BASE_URL", "http://localhost:8080/api/v1")
BATCH = os.environ.get("LMS_SMOKE_BATCH") == "1"
YML = sys.argv[1] if len(sys.argv) > 1 else os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "application.yml")
# 기본 계정의 비밀번호. 값은 어디에도 출력하지 않는다.
PW = os.environ.get("APP_SEED_PASSWORD") or re.search(
    r"\$\{APP_SEED_PASSWORD:([^}]+)\}", open(YML, encoding="utf-8").read()).group(1)
# 스크립트가 생성하는 계정의 초기 비밀번호. 실행할 때마다 새로 생성한다.
NEW_PW = "T" + uuid.uuid4().hex[:14] + "!a1"
sections = []  # [구간 이름, 확인 수, 실패 수]
fails = []
skipped = []


def section(name):
    """이 다음의 확인이 속하는 구간을 시작한다."""
    sections.append([name, 0, 0])
    print(f"\n[{name}]")


def call(method, path, token=None, body=None, multipart=None, raw=False, headers=None):
    """API를 호출하고 (상태 코드, 본문)을 반환한다. raw이면 추출 파일의 내용을 문자열로 반환한다."""
    headers = dict(headers or {})
    data = None
    if token:
        headers["Authorization"] = "Bearer " + token
    if body is not None:
        data = json.dumps(body).encode()
        headers["Content-Type"] = "application/json"
    if multipart is not None:
        b = uuid.uuid4().hex
        parts = []
        for k, v in multipart.items():
            if isinstance(v, tuple):
                parts.append(f'--{b}\r\nContent-Disposition: form-data; name="{k}"; filename="{v[0]}"\r\n'
                             f'Content-Type: application/octet-stream\r\n\r\n'.encode() + v[1] + b"\r\n")
            else:
                parts.append(f'--{b}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode())
        data = b"".join(parts) + f"--{b}--\r\n".encode()
        headers["Content-Type"] = "multipart/form-data; boundary=" + b
    req = urllib.request.Request(BASE + urllib.parse.quote(path, safe="/?=&,:"), data=data, method=method,
                                 headers=headers)
    try:
        with urllib.request.urlopen(req) as r:
            text = r.read().decode("utf-8-sig")
            if raw:
                if not (r.headers.get("Content-Disposition") or "").startswith("attachment"):
                    return r.status, "파일로 내려받는 응답이 아니다(Content-Disposition 누락)"
                return r.status, text
            return r.status, (json.loads(text) if text else None)
    except urllib.error.HTTPError as e:
        text = e.read().decode()
        try:
            return e.code, json.loads(text)
        except ValueError:
            return e.code, text


def format_problem(status, body):
    """모든 응답에 공통인 형식(API 정의서 1.1, 1.3)에 어긋난 것을 문장으로 반환한다. 없으면 None이다."""
    if status == 204:
        return None if body is None else "204인데 본문이 있다"
    if status >= 400:
        if not isinstance(body, dict) or not body.get("code") or not body.get("message"):
            return "오류 응답의 형식이 아니다"
        if not re.match(r"(COMMON|ENROLLMENT|ASSIGNMENT|EXAM|SURVEY|NOTICE)_", body["code"]):
            return "오류 코드에 영역 접두어가 없다"
        if set(body) - {"code", "message", "details", "errors"}:
            return "오류 응답에 정의서에 없는 필드가 있다"
        if bool(body.get("errors")) != (body["code"] == "COMMON_VALIDATION_FAILED"):
            return "errors는 COMMON_VALIDATION_FAILED일 때만 있어야 한다"
        for e in body.get("errors") or []:
            if not (e.get("field") and e.get("code") and e.get("reason")):
                return "errors의 항목에 field, code, reason 가운데 누락된 것이 있다"
        if status == 401 and body["code"] != "COMMON_UNAUTHENTICATED":
            return "401의 코드가 다르다"
        if status == 403 and body["code"] not in ("COMMON_FORBIDDEN", "NOTICE_CREATE_FORBIDDEN"):
            return "403의 코드가 다르다"
        if status == 404 and (body["code"] != "COMMON_NOT_FOUND" or not body.get("details")):
            return "404의 코드가 다르거나 details가 없다"
        return None

    def walk(v):
        if isinstance(v, dict):
            for k, x in v.items():
                if re.match(r"is[A-Z]", k):
                    return f"불리언 필드의 이름에 is가 있다: {k}"
                p = walk(x)
                if p:
                    return p
        elif isinstance(v, list):
            for x in v:
                p = walk(x)
                if p:
                    return p
        elif isinstance(v, str) and re.match(r"\d{4}-\d\d-\d\dT\d\d:", v) and not v.endswith("Z"):
            return f"일시가 UTC(Z)가 아니다: {v}"
        return None

    return walk(body)


def check(name, got, expect_status, cond=None):
    """상태 코드, 공통 형식, 본문의 조건을 확인한다. 조건에서 예외가 발생해도 실패로 처리한다."""
    status, body = got
    problem = None
    if status != expect_status:
        problem = f"상태 코드가 {expect_status}이 아니다"
    else:
        problem = format_problem(status, body)
        if problem is None and cond is not None:
            try:
                if not cond(body):
                    problem = "본문이 조건을 만족하지 않는다"
            except Exception as e:  # 필드가 없거나 타입이 다른 경우
                problem = "조건을 확인하다가 예외가 발생했다: " + repr(e)
    sections[-1][1] += 1
    if problem:
        sections[-1][2] += 1
        fails.append(name)
        print("FAIL", name, status, problem, json.dumps(body, ensure_ascii=False)[:600])
    else:
        print("OK  ", name, status)
    return body if isinstance(body, (dict, list)) else {}


def code(c):
    return lambda b: b["code"] == c


def reason(field, c):
    """검증 실패이고 그 필드의 사유 코드가 c인지 확인하는 조건이다."""
    return lambda b: b["code"] == "COMMON_VALIDATION_FAILED" and (field, c) in [(e["field"], e["code"]) for e in b["errors"]]


def paged(b):
    return set(b) == {"items", "page", "size", "totalElements", "totalPages"}


def instant(text):
    return datetime.datetime.fromisoformat(text)


def login(email, password=None):
    s, b = call("POST", "/auth/login", body={"email": email, "password": password or PW})
    if s != 200:
        sys.exit(f"로그인할 수 없다: {email} {s}")
    return b["accessToken"]


def csv_file(name, text):
    return (name, text.encode("utf-8"))


SEEDED = ["admin", "devmanager", "developer", "manager", "operator", "instructor", "notice", "survey", "learner1",
          "learner2"]
T = {k: login(k + "@example.com") for k in SEEDED}
KST = datetime.timezone(datetime.timedelta(hours=9))  # 서버의 기본 시간대(app.default-time-zone)
now = datetime.datetime.now(KST)
iso = lambda d: d.isoformat(timespec="seconds")
today = now.date()
day = datetime.timedelta(days=1)

section("시스템 관리")
check("auth context", call("GET", "/auth/context", T["learner1"]), 200,
      lambda b: b["name"] == "학습자일" and [r["code"] for r in b["roles"]] == ["LEARNER"]
      and "enrollment:create" in b["permissions"])
users = check("users list", call("GET", "/users?size=100", T["admin"]), 200,
              lambda b: b["totalElements"] == 11 and "passwordHash" not in b["items"][0]
              and sum(u["email"] == "system@example.com" for u in b["items"]) == 1)
uid = {u["email"].split("@")[0]: u["userId"] for u in users.get("items", [])}
check("users by learner 403", call("GET", "/users", T["learner1"]), 403, code("COMMON_FORBIDDEN"))
check("admin business api 403 (classes)", call("GET", "/classes", T["admin"]), 403)
check("admin business api 403 (courses)", call("GET", "/courses", T["admin"]), 403)
check("admin business api 403 (notices)", call("GET", "/published-notices", T["admin"]), 403)
roles = check("roles", call("GET", "/roles?size=50", T["admin"]), 200,
              lambda b: b["totalElements"] == 9 and b["items"][0]["system"] is True
              and "userCount" in b["items"][0] and "permissionCount" in b["items"][0])
rid = {r["code"]: r["id"] for r in roles.get("items", [])}
check("roles paged", call("GET", "/roles?page=0&size=5&sort=name,asc&keyword=과정", T["admin"]), 200,
      lambda b: paged(b) and b["size"] == 5 and 1 <= b["totalElements"] < 9)
check("roles paged 2", call("GET", "/roles?page=1&size=4&sort=createdAt,desc", T["admin"]), 200,
      lambda b: b["page"] == 1 and len(b["items"]) == 4 and b["totalPages"] == 3)
check("role detail", call("GET", f"/roles/{rid['SYSTEM_ADMIN']}", T["admin"]), 200,
      lambda b: len(b["permissions"]) == 13 and b["permissionCount"] == 13 and b["userCount"] == 1)
perms = check("permissions", call("GET", "/permissions", T["admin"]), 200,
              lambda b: len(b) > 50 and all(k in b[0] for k in ("id", "code", "resource", "action")))
pid_of = {p["code"]: p["id"] for p in perms}
check("users paged", call("GET", f"/users?page=0&size=5&sort=name,desc&keyword=학습&status=ACTIVE&roleId={rid['LEARNER']}",
                          T["admin"]), 200, lambda b: paged(b) and b["totalElements"] == 2 and b["items"][0]["roles"][0]["code"] == "LEARNER")
check("users paged 2", call("GET", "/users?page=1&size=3&sort=createdAt,asc&keyword=example.com", T["admin"]), 200,
      lambda b: len(b["items"]) == 3 and b["totalPages"] == 4)
check("users bad sort 400", call("GET", "/users?sort=email,asc", T["admin"]), 400, code("COMMON_VALIDATION_FAILED"))
check("users bad size 400", call("GET", "/users?size=101", T["admin"]), 400, code("COMMON_VALIDATION_FAILED"))

nu = check("user create", call("POST", "/users", T["admin"], {"email": "new@example.com", "name": "신규", "initialPassword": NEW_PW}),
           201, lambda b: b["status"] == "ACTIVE" and [r["code"] for r in b["roles"]] == ["LEARNER"])
check("user create dup email", call("POST", "/users", T["admin"], {"email": "new@example.com", "name": "신규", "initialPassword": NEW_PW}),
      400, code("COMMON_VALIDATION_FAILED"))
check("user create dup email (case)", call("POST", "/users", T["admin"], {"email": "NEW@Example.com", "name": "신규", "initialPassword": NEW_PW}),
      400, code("COMMON_VALIDATION_FAILED"))
check("new user roles = LEARNER", call("GET", f"/users/{nu['userId']}/user-roles", T["admin"]), 200,
      lambda b: [r["roleCode"] for r in b] == ["LEARNER"] and b[0]["roleName"] and "grantedAt" in b[0])
check("user update", call("PUT", f"/users/{nu['userId']}", T["admin"], {"name": "신규수정", "status": "INACTIVE"}), 200,
      lambda b: b["name"] == "신규수정" and b["status"] == "INACTIVE")
check("user update missing field", call("PUT", f"/users/{nu['userId']}", T["admin"], {"name": "신규수정"}), 400,
      code("COMMON_VALIDATION_FAILED"))
check("last admin protected (revoke)", call("DELETE", f"/users/{uid['admin']}/user-roles/{rid['SYSTEM_ADMIN']}", T["admin"]),
      400, code("COMMON_LAST_ADMIN_REQUIRED"))
check("last admin protected (replace)", call("PUT", f"/users/{uid['admin']}/user-roles", T["admin"], {"roleIds": []}),
      400, code("COMMON_LAST_ADMIN_REQUIRED"))
check("last admin protected (inactive)", call("PUT", f"/users/{uid['admin']}", T["admin"], {"name": "시스템관리자", "status": "INACTIVE"}),
      400, code("COMMON_LAST_ADMIN_REQUIRED"))
check("system account protected (update)", call("PUT", f"/users/{uid['system']}", T["admin"], {"name": "시스템", "status": "INACTIVE"}),
      400, code("COMMON_SYSTEM_ACCOUNT_PROTECTED"))
check("system account protected (replace)", call("PUT", f"/users/{uid['system']}/user-roles", T["admin"], {"roleIds": []}),
      400, code("COMMON_SYSTEM_ACCOUNT_PROTECTED"))
check("system account protected (revoke)", call("DELETE", f"/users/{uid['system']}/user-roles/{rid['NOTICE_MANAGER']}", T["admin"]),
      400, code("COMMON_SYSTEM_ACCOUNT_PROTECTED"))
check("system account roles", call("GET", f"/users/{uid['system']}/user-roles", T["admin"]), 200,
      lambda b: sorted(r["roleCode"] for r in b) == ["COURSE_DEV_MANAGER", "COURSE_MANAGER", "NOTICE_MANAGER", "SURVEY_MANAGER"])
check("users export", call("GET", "/users/export?format=csv", T["admin"], raw=True), 200,
      lambda b: "email" in b and "learner1@example.com" in b)
check("users export xlsx unsupported", call("GET", "/users/export?format=xlsx", T["admin"], raw=True), 400)
check("user-roles export", call("GET", "/user-roles/export?format=csv", T["admin"], raw=True), 200,
      lambda b: "SYSTEM_ADMIN" in b)
check("users import validate", call("POST", "/users/import", T["admin"], multipart={
    "mode": "validate",
    "file": csv_file("u.csv", f"email,name,initialPassword\nimp1@example.com,가져오기,{NEW_PW}\nlearner1@example.com,중복,{NEW_PW}\n")}),
      200, lambda b: b["mode"] == "validate" and b["totalRows"] == 2 and b["validRows"] == 1 and b["errorRows"] == 1
      and b["errors"][0]["row"] == 2 and b["errors"][0]["field"] == "email")

# 역할 생성, 수정, 삭제
cr = check("role create", call("POST", "/roles", T["admin"], {"code": "TEMP_ROLE", "name": "임시 역할", "description": None,
                                                              "permissionIds": [pid_of["notice:read"]]}), 201,
           lambda b: b["system"] is False and [p["code"] for p in b["permissions"]] == ["notice:read"])
check("role create dup", call("POST", "/roles", T["admin"], {"code": "TEMP_ROLE", "name": "임시", "description": None, "permissionIds": []}),
      400, code("COMMON_DUPLICATE_CODE"))
check("role create bad permission", call("POST", "/roles", T["admin"], {"code": "TEMP_ROLE2", "name": "임시", "description": None,
                                                                         "permissionIds": [str(uuid.uuid4())]}), 400, code("COMMON_VALIDATION_FAILED"))
check("role update", call("PUT", f"/roles/{cr['id']}", T["admin"], {"name": "임시 역할2", "description": "설명",
                                                                    "permissionIds": [pid_of["notice:read"], pid_of["survey:read"]]}), 200,
      lambda b: b["name"] == "임시 역할2" and b["permissionCount"] == 2 and len(b["permissions"]) == 2)
check("system admin permission protected", call("PUT", f"/roles/{rid['SYSTEM_ADMIN']}", T["admin"],
                                                {"name": "시스템 관리자", "description": None, "permissionIds": [pid_of["user:read"]]}),
      400, code("COMMON_SYSTEM_ROLE_PROTECTED"))
check("system role delete protected", call("DELETE", f"/roles/{rid['LEARNER']}", T["admin"]), 400, code("COMMON_SYSTEM_ROLE_PROTECTED"))
check("role assign to user", call("PUT", f"/users/{nu['userId']}/user-roles", T["admin"], {"roleIds": [rid["LEARNER"], cr["id"]]}), 200,
      lambda b: sorted(r["roleCode"] for r in b) == ["LEARNER", "TEMP_ROLE"])
check("role in use", call("DELETE", f"/roles/{cr['id']}", T["admin"]), 400, code("COMMON_ROLE_IN_USE"))
check("role revoke", call("DELETE", f"/users/{nu['userId']}/user-roles/{cr['id']}", T["admin"]), 204)
check("role delete", call("DELETE", f"/roles/{cr['id']}", T["admin"]), 204)
check("role deleted 404", call("GET", f"/roles/{cr['id']}", T["admin"]), 404, code("COMMON_NOT_FOUND"))

# 추가 계정: 담당이 아닌 운영자, 강사, 과정 개발자(1.4 테스트 ②③④)와 여러 역할(⑥)
def new_user(key, name, role_codes):
    u = check(f"user create {key}", call("POST", "/users", T["admin"], {"email": key + "@example.com", "name": name, "initialPassword": NEW_PW}), 201)
    check(f"user roles replace {key}", call("PUT", f"/users/{u['userId']}/user-roles", T["admin"], {"roleIds": [rid[c] for c in role_codes]}), 200,
          lambda b: sorted(r["roleCode"] for r in b) == sorted(role_codes) and b[0]["grantedBy"] is not None)
    uid[key] = u["userId"]
    T[key] = login(key + "@example.com", NEW_PW)


new_user("operator2", "운영자이", ["COURSE_OPERATOR", "COURSE_INSTRUCTOR"])
new_user("instructor2", "강사이", ["COURSE_INSTRUCTOR"])
new_user("developer2", "과정개발자이", ["COURSE_DEVELOPER"])
check("multi role union", call("GET", "/auth/context", T["operator2"]), 200,
      lambda b: "enrollment:approve" in b["permissions"] and "submission:grade" in b["permissions"] and len(b["roles"]) == 2)
check("multi role revoke one", call("DELETE", f"/users/{uid['operator2']}/user-roles/{rid['COURSE_INSTRUCTOR']}", T["admin"]), 204)
check("multi role after revoke", call("GET", "/auth/context", T["operator2"]), 200,
      lambda b: "enrollment:approve" in b["permissions"] and "submission:grade" not in b["permissions"]
      and [r["code"] for r in b["roles"]] == ["COURSE_OPERATOR"])

section("과정 개발")
pbody = {"title": "자바 기초 개발", "course": {"code": "JAVA_BASIC", "title": "자바 기초", "objective": "목표", "description": None},
         "targetCourseId": None}
p = check("project create", call("POST", "/course-dev-projects", T["developer"], pbody), 201,
          lambda b: b["status"] == "DRAFT" and b["course"]["code"] == "JAVA_BASIC" and b["courseDeveloper"]["userId"] == uid["developer"]
          and b["courseDeveloper"]["name"] == "과정개발자" and b["reviewer"] is None and b["targetCourseId"] is None)
pid = p["id"]
pp = f"/course-dev-projects/{pid}"
check("project create dup code", call("POST", "/course-dev-projects", T["developer"], pbody), 400, code("COMMON_DUPLICATE_CODE"))
check("project create bad code", call("POST", "/course-dev-projects", T["developer"], dict(pbody, course=dict(pbody["course"], code="java"))),
      400, lambda b: b["code"] == "COMMON_VALIDATION_FAILED" and b["errors"])
check("project create by learner 403", call("POST", "/course-dev-projects", T["learner1"], pbody), 403)
p2 = check("project2 create by dev manager", call("POST", "/course-dev-projects", T["devmanager"],
                                                  {"title": "삭제할 프로젝트", "course": {"code": "TMP_DEL", "title": "임시", "objective": None, "description": None},
                                                   "targetCourseId": None}), 201, lambda b: b["courseDeveloper"] is None)
pp2 = f"/course-dev-projects/{p2['id']}"
check("project2 hidden from developer 404", call("GET", pp2, T["developer"]), 404)
check("project2 assign bad role", call("PUT", pp2 + "/assignees", T["devmanager"], {"courseDeveloperId": uid["learner1"], "reviewerId": None}),
      400, code("COMMON_VALIDATION_FAILED"))
check("project2 assign", call("PUT", pp2 + "/assignees", T["devmanager"], {"courseDeveloperId": uid["developer2"], "reviewerId": uid["devmanager"]}),
      200, lambda b: b["courseDeveloper"]["userId"] == uid["developer2"] and b["reviewer"]["name"] == "개발관리자")
check("project2 visible to developer2", call("GET", pp2, T["developer2"]), 200, lambda b: b["counts"]["lessons"] == 0 and b["totalDurationSec"] == 0
      and b["publishedCourseId"] is None)
check("project2 submit incomplete", call("POST", pp2 + "/submit", T["developer2"]), 400, lambda b: b["code"] == "COMMON_VALIDATION_FAILED" and b["errors"])
check("project2 delete by developer 403", call("DELETE", pp2, T["developer2"]), 403)
check("project2 delete", call("DELETE", pp2, T["devmanager"]), 204)
check("project2 gone", call("GET", pp2, T["devmanager"]), 404)
check("project update", call("PUT", pp, T["developer"], {"title": "자바 기초 개발(수정)", "course": {"title": "자바 기초", "objective": "목표2", "description": "설명"}}),
      200, lambda b: b["title"].endswith("(수정)") and b["course"]["objective"] == "목표2" and b["course"]["code"] == "JAVA_BASIC")
check("project detail persisted", call("GET", pp, T["developer"]), 200, lambda b: b["course"]["description"] == "설명" and b["title"].endswith("(수정)"))
check("other developer update 404", call("PUT", pp, T["developer2"], {"title": "x", "course": {"title": "x", "objective": None, "description": None}}), 404)
check("other developer read 404", call("GET", pp, T["developer2"]), 404)
check("other developer curriculum 404", call("GET", pp + "/curriculum", T["developer2"]), 404)
check("other developer add lesson 404", call("POST", pp + "/dev-lessons", T["developer2"], {"title": "x", "sortOrder": 9, "durationSec": 10, "contentUrl": None}), 404)

l1 = check("dev lesson 1", call("POST", pp + "/dev-lessons", T["developer"], {"title": "1차시", "sortOrder": 1, "durationSec": 10, "contentUrl": "/c/1.mp4"}), 201,
           lambda b: b["devLessonId"])
check("project auto DEVELOPING", call("GET", pp, T["developer"]), 200, lambda b: b["status"] == "DEVELOPING")
check("dev lesson 2", call("POST", pp + "/dev-lessons", T["developer"], {"title": "2차시", "sortOrder": 2, "durationSec": 10, "contentUrl": None}), 201)
check("dev lesson dup", call("POST", pp + "/dev-lessons", T["developer"], {"title": "x", "sortOrder": 2, "durationSec": 10, "contentUrl": None}), 400,
      code("COMMON_VALIDATION_FAILED"))
l3 = check("dev lesson 3", call("POST", pp + "/dev-lessons", T["developer"], {"title": "3차시", "sortOrder": 3, "durationSec": 30, "contentUrl": None}), 201)
check("dev lesson update", call("PUT", pp + f"/dev-lessons/{l3['devLessonId']}", T["developer"], {"title": "3차시(수정)", "sortOrder": 4, "durationSec": 40, "contentUrl": "/c/3.mp4"}),
      200, lambda b: b["title"] == "3차시(수정)" and b["sortOrder"] == 4 and b["durationSec"] == 40 and b["contentUrl"] == "/c/3.mp4")
check("dev lesson update persisted", call("GET", pp + "/curriculum", T["developer"]), 200,
      lambda b: [x["sortOrder"] for x in b["lessons"]] == [1, 2, 4] and b["lessons"][2]["title"] == "3차시(수정)")
check("dev lesson delete", call("DELETE", pp + f"/dev-lessons/{l3['devLessonId']}", T["developer"]), 204)
check("dev lessons import validate", call("POST", pp + "/dev-lessons/import", T["developer"], multipart={
    "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,5,60,\n중복,1,60,\n")}), 200,
      lambda b: b["mode"] == "validate" and b["totalRows"] == 2 and b["validRows"] == 1 and b["errors"][0]["row"] == 2 and b["createdCount"] is None)
check("dev lessons import by dev manager 403", call("POST", pp + "/dev-lessons/import", T["devmanager"], multipart={
    "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,5,60,\n")}), 403)
da = check("dev assignment", call("POST", pp + "/dev-assignments", T["developer"], {"title": "과제", "description": "설명", "maxScore": 50, "required": False, "sortOrder": 1}), 201)
check("dev assignment update", call("PUT", pp + f"/dev-assignments/{da['devAssignmentId']}", T["developer"],
                                    {"title": "과제", "description": "설명", "maxScore": 100, "required": True, "sortOrder": 1}), 200,
      lambda b: b["maxScore"] == 100 and b["required"] is True)
da2 = check("dev assignment 2", call("POST", pp + "/dev-assignments", T["developer"], {"title": "지울 과제", "description": "설명", "sortOrder": 2}), 201)
check("dev assignment delete", call("DELETE", pp + f"/dev-assignments/{da2['devAssignmentId']}", T["developer"]), 204)
de = check("dev exam", call("POST", pp + "/dev-exams", T["developer"], {"title": "시험", "timeLimitMin": 10, "passScore": 50, "maxAttempts": 1, "required": False, "sortOrder": 1}), 201)
check("dev exam update", call("PUT", pp + f"/dev-exams/{de['devExamId']}", T["developer"],
                              {"title": "시험", "timeLimitMin": 30, "passScore": 60, "maxAttempts": 2, "required": True, "sortOrder": 1}), 200,
      lambda b: b["timeLimitMin"] == 30 and b["passScore"] == 60 and b["maxAttempts"] == 2 and b["required"] is True)
dq = pp + f"/dev-exams/{de['devExamId']}/dev-exam-questions"
check("dev q1", call("POST", dq, T["developer"], {"type": "MULTIPLE", "question": "1+1?", "choices": ["1", "2", "3"], "answer": "2", "points": 50, "sortOrder": 1}), 201)
check("dev q bad answer", call("POST", dq, T["developer"], {"type": "MULTIPLE", "question": "1+1?", "choices": ["1", "2", "3"], "answer": "7", "points": 50, "sortOrder": 5}), 400,
      code("COMMON_VALIDATION_FAILED"))
check("dev q2", call("POST", dq, T["developer"], {"type": "ESSAY", "question": "서술하라", "choices": None, "answer": None, "points": 50, "sortOrder": 2}), 201)
check("dev q dup order", call("POST", dq, T["developer"], {"type": "SHORT", "question": "수도?", "choices": None, "answer": "서울", "points": 10, "sortOrder": 2}), 400)
q3 = check("dev q3", call("POST", dq, T["developer"], {"type": "SHORT", "question": "수도?", "choices": None, "answer": "서울", "points": 10, "sortOrder": 3}), 201)
check("dev q3 update", call("PUT", dq + f"/{q3['devExamQuestionId']}", T["developer"],
                            {"type": "MULTIPLE", "question": "수도는?", "choices": ["서울", "부산"], "answer": "1", "points": 20, "sortOrder": 3}), 200,
      lambda b: b["type"] == "MULTIPLE" and b["choices"] == ["서울", "부산"] and b["answer"] == "1" and b["points"] == 20)
check("dev q3 delete", call("DELETE", dq + f"/{q3['devExamQuestionId']}", T["developer"]), 204)
check("dev questions import validate", call("POST", dq + "/import", T["developer"], multipart={
    "mode": "validate", "file": csv_file("q.csv", "type,question,choices,answer,points,sortOrder\nMULTIPLE,2+2?,3|4|5,2,10,3\nSHORT,수도?,,,10,4\nESSAY,쓰라,,,10,1\n")}),
      200, lambda b: b["totalRows"] == 3 and b["validRows"] == 1 and b["errorRows"] == 2)
de2 = check("dev exam 2", call("POST", pp + "/dev-exams", T["developer"], {"title": "지울 시험", "timeLimitMin": 10, "passScore": 50, "maxAttempts": 1, "sortOrder": 2}), 201)
check("dev exam 2 question", call("POST", pp + f"/dev-exams/{de2['devExamId']}/dev-exam-questions", T["developer"],
                                  {"type": "ESSAY", "question": "q", "choices": None, "answer": None, "points": 10, "sortOrder": 1}), 201)
check("dev exam delete with questions", call("DELETE", pp + f"/dev-exams/{de2['devExamId']}", T["developer"]), 204)
sq3 = [{"type": "RATING", "question": "만족?", "choices": None, "sortOrder": 1}, {"type": "CHOICE", "question": "추천?", "choices": ["예", "아니오"], "sortOrder": 2},
       {"type": "TEXT", "question": "의견", "choices": None, "sortOrder": 3}]
ds = check("dev survey", call("POST", pp + "/dev-surveys", T["developer"], {"title": "만족도", "required": False, "sortOrder": 1, "questions": sq3[:1]}), 201)
check("dev survey bad choice", call("POST", pp + "/dev-surveys", T["developer"], {"title": "x", "required": False, "sortOrder": 2,
                                                                                 "questions": [{"type": "CHOICE", "question": "q", "choices": None, "sortOrder": 1}]}), 400)
check("dev survey update", call("PUT", pp + f"/dev-surveys/{ds['devSurveyId']}", T["developer"], {"title": "만족도 조사", "required": True, "sortOrder": 1, "questions": sq3}), 200,
      lambda b: b["title"] == "만족도 조사" and b["required"] is True and len(b["questions"]) == 3 and b["questions"][1]["choices"] == ["예", "아니오"])
ds2 = check("dev survey 2", call("POST", pp + "/dev-surveys", T["developer"], {"title": "지울 설문", "sortOrder": 2, "questions": sq3[:1]}), 201)
check("dev survey delete", call("DELETE", pp + f"/dev-surveys/{ds2['devSurveyId']}", T["developer"]), 204)
check("curriculum", call("GET", pp + "/curriculum", T["developer"]), 200,
      lambda b: len(b["lessons"]) == 2 and len(b["assignments"]) == 1 and len(b["exams"]) == 1 and len(b["exams"][0]["questions"]) == 2
      and b["exams"][0]["questions"][0]["answer"] == "2" and b["exams"][0]["questions"][0]["choices"] == ["1", "2", "3"]
      and b["exams"][0]["required"] is True and b["assignments"][0]["required"] is True and len(b["surveys"]) == 1
      and len(b["surveys"][0]["questions"]) == 3 and b["surveys"][0]["required"] is True)
check("project detail counts", call("GET", pp, T["devmanager"]), 200,
      lambda b: b["counts"] == {"lessons": 2, "assignments": 1, "exams": 1, "examQuestions": 2, "surveys": 1, "surveyQuestions": 3}
      and b["totalDurationSec"] == 20)
check("project list dev manager", call("GET", "/course-dev-projects", T["devmanager"]), 200, lambda b: b["totalElements"] == 1 and b["items"][0]["course"]["code"] == "JAVA_BASIC")
check("project list paged", call("GET", "/course-dev-projects?page=0&size=5&sort=updatedAt,desc&keyword=자바&status=DRAFT&status=DEVELOPING&mine=true", T["developer"]), 200,
      lambda b: paged(b) and b["totalElements"] == 1)
check("project list keyword code", call("GET", "/course-dev-projects?page=0&size=5&sort=title,asc&keyword=java_basic", T["developer"]), 200, lambda b: b["totalElements"] == 1)
check("project list keyword none", call("GET", "/course-dev-projects?sort=createdAt,asc&keyword=없는말", T["developer"]), 200, lambda b: b["totalElements"] == 0)
check("project list other developer empty", call("GET", "/course-dev-projects", T["developer2"]), 200, lambda b: b["totalElements"] == 0)
check("project list bad sort", call("GET", "/course-dev-projects?sort=status,asc", T["developer"]), 400)
check("submit", call("POST", pp + "/submit", T["developer"]), 200, lambda b: b["status"] == "REVIEWING" and b["courseDevProjectId"] == pid and b["submittedAt"])
check("locked", call("POST", pp + "/dev-lessons", T["developer"], {"title": "3", "sortOrder": 3, "durationSec": 10, "contentUrl": None}), 400, code("COMMON_INVALID_STATE"))
check("locked project update", call("PUT", pp, T["developer"], {"title": "x", "course": {"title": "x", "objective": None, "description": None}}), 400, code("COMMON_INVALID_STATE"))
check("approve by developer 403", call("POST", pp + "/approve", T["developer"], {}), 403)
check("reject without reason", call("POST", pp + "/reject", T["devmanager"], {}), 400, code("COMMON_VALIDATION_FAILED"))
check("reject", call("POST", pp + "/reject", T["devmanager"], {"reason": "보완 필요"}), 200, lambda b: b["status"] == "REJECTED" and b["reviewedAt"])
check("rejected detail", call("GET", pp, T["developer"]), 200, lambda b: b["status"] == "REJECTED" and b["rejectReason"] == "보완 필요")
check("fix after reject", call("PUT", pp + f"/dev-lessons/{l1['devLessonId']}", T["developer"], {"title": "1차시", "sortOrder": 1, "durationSec": 10, "contentUrl": "/c/1.mp4"}), 200)
check("rejected to DEVELOPING", call("GET", pp, T["developer"]), 200, lambda b: b["status"] == "DEVELOPING")
check("resubmit", call("POST", pp + "/submit", T["developer"]), 200, lambda b: b["status"] == "REVIEWING")
check("reject reason cleared", call("GET", pp, T["developer"]), 200, lambda b: b["rejectReason"] is None and b["submittedAt"])
check("publish before approve", call("POST", pp + "/publish-course", T["devmanager"], {}), 400, code("COMMON_INVALID_STATE"))
check("approve", call("POST", pp + "/approve", T["devmanager"], {"comment": "ok"}), 200, lambda b: b["status"] == "APPROVED" and b["reviewedAt"])
check("approve again", call("POST", pp + "/approve", T["devmanager"], {"comment": "ok"}), 400, code("COMMON_INVALID_STATE"))
check("publish by developer 403", call("POST", pp + "/publish-course", T["developer"], {}), 403)
m = check("publish course", call("POST", pp + "/publish-course", T["devmanager"], {"defaultMinProgressRate": 50, "deprecatePrevious": False}), 201,
          lambda b: b["versionNo"] == 1 and b["code"] == "JAVA_BASIC" and b["status"] == "ACTIVE" and b["publishedAt"]
          and b["counts"] == {"lessons": 2, "assignments": 1, "exams": 1, "examQuestions": 2, "surveys": 1, "surveyQuestions": 3})
mid = m["id"]
check("publish again", call("POST", pp + "/publish-course", T["devmanager"], {}), 400, code("COMMON_INVALID_STATE"))
check("project publishedCourseId", call("GET", pp, T["devmanager"]), 200, lambda b: b["publishedCourseId"] == mid)
check("published project delete", call("DELETE", pp, T["devmanager"]), 400, code("COMMON_INVALID_STATE"))
check("course detail", call("GET", f"/courses/{mid}", T["manager"]), 200,
      lambda b: len(b["lessons"]) == 2 and len(b["assignments"]) == 1 and len(b["exams"][0]["questions"]) == 2 and len(b["surveys"][0]["questions"]) == 3
      and b["sourceProjectId"] == pid and float(b["defaultMinProgressRate"]) == 50.0 and b["objective"] == "목표2" and b["classCount"] == 0
      and b["exams"][0]["required"] is True and b["surveys"][0]["questions"][1]["choices"] == ["예", "아니오"])
check("course list", call("GET", "/courses", T["developer"]), 200, lambda b: b["totalElements"] == 1 and b["items"][0]["classCount"] == 0)
check("course list paged", call("GET", "/courses?page=0&size=5&sort=title,asc&keyword=자바&status=ACTIVE&code=JAVA_BASIC", T["manager"]), 200,
      lambda b: paged(b) and b["totalElements"] == 1)
check("course list sort versionNo", call("GET", "/courses?page=0&size=5&sort=versionNo,desc&keyword=없는말", T["manager"]), 200, lambda b: b["totalElements"] == 0)
check("course list sort publishedAt", call("GET", "/courses?sort=publishedAt,asc&status=DEPRECATED", T["manager"]), 200, lambda b: b["totalElements"] == 0)
check("course list by learner 403", call("GET", "/courses", T["learner1"]), 403)
check("course update by manager 403", call("PUT", f"/courses/{mid}", T["manager"], {"title": "자바 기초", "objective": "o", "description": None, "defaultMinProgressRate": 50}), 403)
check("course update", call("PUT", f"/courses/{mid}", T["devmanager"], {"title": "자바 기초 과정", "objective": "목표3", "description": None, "defaultMinProgressRate": 50}), 200,
      lambda b: b["title"] == "자바 기초 과정" and b["objective"] == "목표3" and b["description"] is None)
check("course update persisted", call("GET", f"/courses/{mid}", T["devmanager"]), 200, lambda b: b["title"] == "자바 기초 과정")
check("dev export", call("GET", pp + "/export?format=csv", T["devmanager"], raw=True), 200, lambda b: "itemType" in b and "1차시" in b)
check("dev export by developer 403", call("GET", pp + "/export?format=csv", T["developer"], raw=True), 403)
check("courses export", call("GET", "/courses/export?format=csv&keyword=자바", T["devmanager"], raw=True), 200, lambda b: "JAVA_BASIC" in b)

# 개정 프로젝트: 과정의 표준 구성을 복사해 시작하고 버전 2로 등록한다
rv = check("revision project create", call("POST", "/course-dev-projects", T["developer"],
                                           {"title": "자바 기초 개정", "course": {"code": "JAVA_BASIC", "title": "자바 기초 개정판", "objective": None, "description": None},
                                            "targetCourseId": mid}), 201, lambda b: b["targetCourseId"] == mid)
rp = f"/course-dev-projects/{rv['id']}"
check("revision wrong code", call("POST", "/course-dev-projects", T["developer"],
                                  {"title": "x", "course": {"code": "OTHER_CODE", "title": "x", "objective": None, "description": None}, "targetCourseId": mid}), 400)
check("revision target missing", call("POST", "/course-dev-projects", T["developer"],
                                      {"title": "x", "course": {"code": "JAVA_BASIC", "title": "x", "objective": None, "description": None}, "targetCourseId": str(uuid.uuid4())}), 404)
check("revision curriculum copied", call("GET", rp + "/curriculum", T["developer"]), 200,
      lambda b: len(b["lessons"]) == 2 and len(b["exams"][0]["questions"]) == 2 and len(b["surveys"][0]["questions"]) == 3 and len(b["assignments"]) == 1
      and b["exams"][0]["questions"][0]["choices"] == ["1", "2", "3"])
check("revision submit", call("POST", rp + "/submit", T["developer"]), 200)
check("revision approve", call("POST", rp + "/approve", T["devmanager"], {"comment": None}), 200)
m2 = check("revision publish", call("POST", rp + "/publish-course", T["devmanager"], {"defaultMinProgressRate": 80, "deprecatePrevious": False}), 201,
           lambda b: b["versionNo"] == 2 and b["code"] == "JAVA_BASIC")
check("course list two versions", call("GET", "/courses?code=JAVA_BASIC&sort=versionNo,desc", T["manager"]), 200,
      lambda b: b["totalElements"] == 2 and b["items"][0]["versionNo"] == 2 and b["items"][1]["status"] == "ACTIVE")

section("차수 개설")
cbody = {"courseId": mid, "cohortName": "1차", "title": "자바 기초 1차", "description": None, "applyStartAt": iso(now - datetime.timedelta(hours=1)),
         "applyEndAt": iso(now + day), "capacity": 1, "minProgressRate": None, "startDate": str(today), "endDate": str(today + 30 * day),
         "operatorIds": [uid["operator"]], "instructorIds": [uid["instructor"]]}
check("class create by operator 403", call("POST", "/classes", T["operator"], cbody), 403)
check("class create by learner 403", call("POST", "/classes", T["learner1"], cbody), 403)
check("class create bad instructor", call("POST", "/classes", T["manager"], dict(cbody, instructorIds=[uid["learner1"]])), 400, code("COMMON_VALIDATION_FAILED"))
check("class create bad period", call("POST", "/classes", T["manager"], dict(cbody, startDate=str(today + 40 * day))), 400, code("COMMON_VALIDATION_FAILED"))
c = check("class create", call("POST", "/classes", T["manager"], cbody), 201,
          lambda b: b["status"] == "DRAFT" and b["copied"] == {"lessons": 2, "assignments": 1, "exams": 1, "examQuestions": 2, "surveys": 1, "surveyQuestions": 3}
          and [x["name"] for x in b["operators"]] == ["운영자"] and [x["userId"] for x in b["instructors"]] == [uid["instructor"]] and b["courseId"] == mid and b["courseVersion"] == 1
          and float(b["minProgressRate"]) == 50.0 and b["lessonCount"] == 2 and b["enrolledCount"] == 0 and b["createdBy"] == uid["manager"])
cid = c["id"]
c2 = check("class2 create (no operator)", call("POST", "/classes", T["manager"], dict(cbody, cohortName="2차", title="자바 기초 2차", operatorIds=[], instructorIds=[])), 201,
           lambda b: b["operators"] == [] and b["instructors"] == [])
cid2 = c2["id"]
# 복제한 과제, 시험, 설문의 일정은 차수의 학습 기간으로 정한다(3장 ③ 처리 3)
first, last = (datetime.datetime.combine(d, t, KST) for d, t in ((today, datetime.time(0, 0)), (today + 30 * day, datetime.time(23, 59, 59))))
check("copied assignment due", call("GET", f"/classes/{cid}/assignments", T["operator"]), 200, lambda b: [instant(x["dueAt"]) for x in b] == [last])
check("copied exam period", call("GET", f"/classes/{cid}/exams", T["operator"]), 200, lambda b: [(instant(x["openAt"]), instant(x["closeAt"])) for x in b] == [(first, last)])
check("copied survey period", call("GET", f"/classes/{cid}/surveys", T["operator"]), 200, lambda b: [(instant(x["openAt"]), instant(x["closeAt"])) for x in b] == [(first, last)])
check("course classCount", call("GET", f"/courses/{mid}", T["manager"]), 200, lambda b: b["classCount"] == 2)
check("learner sees no draft", call("GET", f"/classes/{cid}", T["learner1"]), 404)
check("learner draft lessons 404", call("GET", f"/classes/{cid}/lessons", T["learner1"]), 404)
check("learner list status=DRAFT empty", call("GET", "/classes?status=DRAFT", T["learner1"]), 200, lambda b: b["totalElements"] == 0)
check("operator other class 404", call("GET", f"/classes/{cid2}", T["operator"]), 404)
check("operator mine", call("GET", "/classes?mine=true", T["operator"]), 200, lambda b: b["totalElements"] == 1 and b["items"][0]["id"] == cid)
check("manager mine empty", call("GET", "/classes?mine=true", T["manager"]), 200, lambda b: b["totalElements"] == 0)
check("class list paged", call("GET", f"/classes?page=0&size=5&sort=startDate,desc&keyword=자바&status=DRAFT&courseId={mid}", T["manager"]), 200,
      lambda b: paged(b) and b["totalElements"] == 2)
check("class list sort applyEndAt", call("GET", "/classes?page=0&size=1&sort=applyEndAt,asc", T["manager"]), 200, lambda b: len(b["items"]) == 1 and b["totalPages"] == 2)
check("class list sort title", call("GET", "/classes?page=1&size=1&sort=title,desc&keyword=없는말", T["manager"]), 200, lambda b: b["totalElements"] == 0)
check("class list sort createdAt", call("GET", "/classes?sort=createdAt,desc", T["instructor"]), 200, lambda b: b["totalElements"] == 1)
check("class list bad sort 400", call("GET", "/classes?sort=capacity,asc", T["manager"]), 400, code("COMMON_VALIDATION_FAILED"))
ubody = {k: v for k, v in cbody.items() if k not in ("courseId", "operatorIds", "instructorIds")}
check("class update by manager 403", call("PUT", f"/classes/{cid}", T["manager"], dict(ubody, minProgressRate=50)), 403)
check("class update", call("PUT", f"/classes/{cid}", T["operator"], dict(ubody, minProgressRate=50, description="설명", title="자바 기초 1차(수정)")), 200,
      lambda b: b["description"] == "설명" and b["title"].endswith("(수정)") and b["capacity"] == 1)
check("class update persisted", call("GET", f"/classes/{cid}", T["manager"]), 200, lambda b: b["description"] == "설명" and [x["userId"] for x in b["operators"]] == [uid["operator"]])
check("class update other operator 404", call("PUT", f"/classes/{cid}", T["operator2"], dict(ubody, minProgressRate=50)), 404)
check("assign bad role", call("PUT", f"/classes/{cid2}/assignees", T["manager"], {"operatorIds": [uid["instructor2"]], "instructorIds": []}), 400, code("COMMON_VALIDATION_FAILED"))
check("assign by operator 403", call("PUT", f"/classes/{cid2}/assignees", T["operator"], {"operatorIds": [uid["operator"]], "instructorIds": []}), 403)
check("assign", call("PUT", f"/classes/{cid2}/assignees", T["manager"], {"operatorIds": [uid["operator2"]], "instructorIds": [uid["instructor2"]]}), 200,
      lambda b: b["classId"] == cid2 and [(x["userId"], x["email"]) for x in b["operators"]] == [(uid["operator2"], "operator2@example.com")]
      and [x["name"] for x in b["instructors"]] == ["강사이"])
check("assign persisted", call("GET", f"/classes/{cid2}", T["operator2"]), 200, lambda b: [x["userId"] for x in b["instructors"]] == [uid["instructor2"]])
# 차시
nl = check("lesson create", call("POST", f"/classes/{cid}/lessons", T["operator"], {"title": "3차시", "sortOrder": 3, "durationSec": 20, "contentUrl": None}), 201, lambda b: b["lessonId"])
check("lesson create dup order", call("POST", f"/classes/{cid}/lessons", T["operator"], {"title": "3차시", "sortOrder": 3, "durationSec": 20, "contentUrl": None}), 400, code("COMMON_VALIDATION_FAILED"))
check("lesson create by manager 403", call("POST", f"/classes/{cid}/lessons", T["manager"], {"title": "4차시", "sortOrder": 4, "durationSec": 20, "contentUrl": None}), 403)
check("lesson update", call("PUT", f"/classes/{cid}/lessons/{nl['lessonId']}", T["operator"], {"title": "3차시(수정)", "sortOrder": 5, "durationSec": 25, "contentUrl": "/c/3.mp4"}), 200,
      lambda b: b["title"] == "3차시(수정)" and b["sortOrder"] == 5 and b["durationSec"] == 25 and b["classId"] == cid)
check("lesson list staff", call("GET", f"/classes/{cid}/lessons", T["manager"]), 200, lambda b: [x["sortOrder"] for x in b] == [1, 2, 5] and b[2]["contentUrl"] == "/c/3.mp4")
check("lesson delete", call("DELETE", f"/classes/{cid}/lessons/{nl['lessonId']}", T["operator"]), 204)
check("lesson import validate", call("POST", f"/classes/{cid}/lessons/import", T["operator"], multipart={
    "mode": "validate", "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,3,60,\n중복,1,60,\n")}), 200,
      lambda b: b["mode"] == "validate" and b["totalRows"] == 2 and b["validRows"] == 1 and b["errorRows"] == 1)
check("lesson import by manager 403", call("POST", f"/classes/{cid2}/lessons/import", T["manager"], multipart={
    "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,3,60,\n")}), 403)
check("lesson import other operator 404", call("POST", f"/classes/{cid2}/lessons/import", T["operator"], multipart={
    "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,3,60,\n")}), 404)
check("manager open 403", call("POST", f"/classes/{cid}/open", T["manager"]), 403)
check("apply before open", call("POST", f"/classes/{cid}/enrollments", T["learner1"]), 404)
check("open", call("POST", f"/classes/{cid}/open", T["operator"]), 200, lambda b: b["status"] == "OPEN" and b["warnings"] == [] and b["classId"] == cid)
check("open again", call("POST", f"/classes/{cid}/open", T["operator"]), 400, code("COMMON_INVALID_STATE"))
check("open class2", call("POST", f"/classes/{cid2}/open", T["operator2"]), 200, lambda b: b["status"] == "OPEN")
check("learner list", call("GET", "/classes?applyStatus=OPEN&sort=title,asc", T["learner1"]), 200,
      lambda b: b["totalElements"] == 2 and b["items"][0]["applyStatus"] == "OPEN" and b["items"][0]["myEnrollmentStatus"] is None)
check("lessons hidden url", call("GET", f"/classes/{cid}/lessons", T["learner1"]), 200, lambda b: len(b) == 2 and b[0]["contentUrl"] is None)
check("open class update limited", call("PUT", f"/classes/{cid}", T["operator"], dict(ubody, minProgressRate=70, description="설명", title="자바 기초 1차(수정)")), 400)
check("open class update title", call("PUT", f"/classes/{cid}", T["operator"], dict(ubody, minProgressRate=50, description="설명2", title="자바 기초 1차")), 200,
      lambda b: b["title"] == "자바 기초 1차" and b["status"] == "OPEN")

section("수강 신청")
check("apply by manager 403", call("POST", f"/classes/{cid}/enrollments", T["manager"]), 403)
# 권한은 있지만 접근 범위 밖이면 목록은 비어 있고 단건과 하위 목록은 404이다(6.2)
check("my enrollments by operator empty", call("GET", "/enrollments", T["operator"]), 200, lambda b: b["totalElements"] == 0)
e1 = check("apply 1", call("POST", f"/classes/{cid}/enrollments", T["learner1"]), 201, lambda b: b["status"] == "APPLIED" and b["waitingNo"] is None)
check("apply dup", call("POST", f"/classes/{cid}/enrollments", T["learner1"]), 400, code("ENROLLMENT_ALREADY_APPLIED"))
check("class counts after apply", call("GET", f"/classes/{cid}", T["learner1"]), 200,
      lambda b: b["enrolledCount"] == 1 and b["applyStatus"] == "APPLIED" and b["myEnrollmentStatus"] == "APPLIED")
check("class FULL for learner2", call("GET", "/classes?applyStatus=FULL", T["learner2"]), 200, lambda b: b["totalElements"] == 1 and b["items"][0]["id"] == cid)
e2 = check("apply 2 waiting", call("POST", f"/classes/{cid}/enrollments", T["learner2"]), 201, lambda b: b["status"] == "WAITING" and b["waitingNo"] == 1)
check("class enrollments by learner 404", call("GET", f"/classes/{cid}/enrollments", T["learner1"]), 404)
check("class enrollments other operator 404", call("GET", f"/classes/{cid}/enrollments", T["operator2"]), 404)
check("class enrollments", call("GET", f"/classes/{cid}/enrollments?page=0&size=5&sort=name,asc&keyword=학습", T["operator"]), 200,
      lambda b: paged(b) and b["totalElements"] == 2 and b["items"][0]["userName"] and b["items"][0]["email"].endswith("@example.com")
      and b["items"][0]["classTitle"] == "자바 기초 1차")
check("class enrollments waiting", call("GET", f"/classes/{cid}/enrollments?page=0&size=5&sort=waitingNo,asc&status=WAITING&keyword=learner2", T["manager"]), 200,
      lambda b: b["totalElements"] == 1 and b["items"][0]["waitingNo"] == 1 and b["items"][0]["canCancel"] is True)
check("class enrollments multi status", call("GET", f"/classes/{cid}/enrollments?sort=appliedAt,desc&status=APPLIED&status=WAITING&completed=false", T["instructor"]), 200,
      lambda b: b["totalElements"] == 2)
check("class enrollments completed", call("GET", f"/classes/{cid}/enrollments?sort=progressRate,desc&completed=true", T["operator"]), 200, lambda b: b["totalElements"] == 0)
check("approve waiting invalid", call("POST", f"/enrollments/{e2['enrollmentId']}/approve", T["operator"]), 400, code("COMMON_INVALID_STATE"))
check("cancel mine", call("DELETE", f"/enrollments/{e1['enrollmentId']}", T["learner1"]), 204)
check("cancel again", call("DELETE", f"/enrollments/{e1['enrollmentId']}", T["learner1"]), 400, code("COMMON_INVALID_STATE"))
check("promoted", call("GET", f"/enrollments/{e2['enrollmentId']}", T["learner2"]), 200,
      lambda b: b["status"] == "APPLIED" and b["waitingNo"] is None and b["canCancel"] is True and b["classId"] == cid)
check("count after promote", call("GET", f"/classes/{cid}", T["manager"]), 200, lambda b: b["enrolledCount"] == 1 and b["waitingCount"] == 0)
check("other's enrollment 404", call("GET", f"/enrollments/{e2['enrollmentId']}", T["learner1"]), 404)
check("other's enrollment cancel 404", call("DELETE", f"/enrollments/{e2['enrollmentId']}", T["learner1"]), 404)
check("reject other operator 404", call("POST", f"/enrollments/{e2['enrollmentId']}/reject", T["operator2"], {"reason": "사유"}), 404)
check("reject by learner 403", call("POST", f"/enrollments/{e2['enrollmentId']}/reject", T["learner2"], {"reason": "사유"}), 403)
check("reject no reason", call("POST", f"/enrollments/{e2['enrollmentId']}/reject", T["operator"], {}), 400, code("COMMON_VALIDATION_FAILED"))
check("reject", call("POST", f"/enrollments/{e2['enrollmentId']}/reject", T["operator"], {"reason": "사유"}), 200,
      lambda b: b["status"] == "CANCELED" and b["enrollmentId"] == e2["enrollmentId"])
check("count after reject", call("GET", f"/classes/{cid}", T["manager"]), 200, lambda b: b["enrolledCount"] == 0)
e1 = check("re-apply 1", call("POST", f"/classes/{cid}/enrollments", T["learner1"]), 201, lambda b: b["status"] == "APPLIED")
eid = e1["enrollmentId"]
check("approve by instructor 403", call("POST", f"/enrollments/{eid}/approve", T["instructor"]), 403)
check("approve by manager 403", call("POST", f"/enrollments/{eid}/approve", T["manager"]), 403)
check("progress before approve", call("GET", f"/classes/{cid}/assignments", T["learner1"]), 404)
check("approve", call("POST", f"/enrollments/{eid}/approve", T["operator"]), 200, lambda b: b["status"] == "ENROLLED" and b["enrollmentId"] == eid)
check("my enrollments", call("GET", "/enrollments?status=ENROLLED&sort=endDate,desc&page=0&size=5&keyword=자바", T["learner1"]), 200,
      lambda b: paged(b) and b["totalElements"] == 1 and b["items"][0]["totalLessons"] == 2 and b["items"][0]["completed"] is False
      and b["items"][0]["approvedAt"] and b["items"][0]["assignmentTotal"] == 1 and b["items"][0]["examTotal"] == 1 and b["items"][0]["surveyTotal"] == 1
      and b["items"][0]["canCancel"] is False and b["items"][0]["userId"] == uid["learner1"])
check("my enrollments all", call("GET", "/enrollments?status=ENROLLED&status=CANCELED&sort=appliedAt,asc", T["learner1"]), 200, lambda b: b["totalElements"] == 2)
check("my enrollments sort approvedAt", call("GET", "/enrollments?sort=approvedAt,desc&keyword=없는말", T["learner1"]), 200, lambda b: b["totalElements"] == 0)
# 다른 차수의 신청은 담당이 아닌 운영자가 처리할 수 없다(1.4 테스트 ②). 강제 취소도 함께 확인한다
f1 = check("class2 apply", call("POST", f"/classes/{cid2}/enrollments", T["learner2"]), 201, lambda b: b["status"] == "APPLIED")
f2 = check("class2 apply waiting", call("POST", f"/classes/{cid2}/enrollments", T["learner1"]), 201, lambda b: b["status"] == "WAITING" and b["waitingNo"] == 1)
check("class2 approve other operator 404", call("POST", f"/enrollments/{f1['enrollmentId']}/approve", T["operator"]), 404)
check("class2 force-cancel other operator 404", call("POST", f"/enrollments/{f1['enrollmentId']}/force-cancel", T["operator"], {"reason": "사유"}), 404)
check("class2 approve", call("POST", f"/enrollments/{f1['enrollmentId']}/approve", T["operator2"]), 200, lambda b: b["status"] == "ENROLLED")
check("class2 force-cancel", call("POST", f"/enrollments/{f1['enrollmentId']}/force-cancel", T["operator2"], {"reason": "운영 사유"}), 200,
      lambda b: b["status"] == "CANCELED" and b["enrollmentId"] == f1["enrollmentId"])
check("class2 waiting promoted", call("GET", f"/enrollments/{f2['enrollmentId']}", T["learner1"]), 200, lambda b: b["status"] == "APPLIED" and b["waitingNo"] is None)
check("class2 force-cancel again", call("POST", f"/enrollments/{f1['enrollmentId']}/force-cancel", T["operator2"], {"reason": "운영 사유"}), 400, code("COMMON_INVALID_STATE"))
check("class2 cancel promoted", call("DELETE", f"/enrollments/{f2['enrollmentId']}", T["learner1"]), 204)
check("class2 counts", call("GET", f"/classes/{cid2}", T["operator2"]), 200, lambda b: b["enrolledCount"] == 0 and b["waitingCount"] == 0)

section("운영")
due = iso(now + 10 * day)
xa = check("assignment create", call("POST", f"/classes/{cid}/assignments", T["operator"], {"title": "추가 과제", "description": "설명", "dueAt": due, "maxScore": 50, "required": False}), 201,
           lambda b: b["assignmentId"])
check("assignment create by instructor 403", call("POST", f"/classes/{cid}/assignments", T["instructor"], {"title": "x", "description": "설명", "dueAt": due, "maxScore": 50, "required": False}), 403)
check("assignment create other operator 404", call("POST", f"/classes/{cid}/assignments", T["operator2"], {"title": "x", "description": "설명", "dueAt": due, "maxScore": 50, "required": False}), 404)
check("assignment update", call("PUT", f"/assignments/{xa['assignmentId']}", T["operator"], {"title": "추가 과제(수정)", "description": "설명", "dueAt": due, "maxScore": 70, "required": False}), 200,
      lambda b: b["title"] == "추가 과제(수정)" and b["maxScore"] == 70 and b["required"] is False and b["classId"] == cid)
check("assignment list staff", call("GET", f"/classes/{cid}/assignments", T["operator"]), 200,
      lambda b: len(b) == 2 and all(x["mySubmission"] is None and x["submissionCount"] == 0 for x in b))
check("assignment delete", call("DELETE", f"/assignments/{xa['assignmentId']}", T["operator"]), 204)
ebody = {"title": "추가 시험", "timeLimitMin": 10, "passScore": 50, "maxAttempts": 1, "required": False, "openAt": iso(now - day), "closeAt": iso(now + 10 * day)}
xe = check("exam create", call("POST", f"/classes/{cid}/exams", T["operator"], ebody), 201, lambda b: b["examId"])
check("exam create bad period", call("POST", f"/classes/{cid}/exams", T["operator"], dict(ebody, closeAt=iso(now - 2 * day))), 400, code("COMMON_VALIDATION_FAILED"))
check("exam update", call("PUT", f"/exams/{xe['examId']}", T["operator"], dict(ebody, title="추가 시험(수정)", timeLimitMin=20)), 200,
      lambda b: b["title"] == "추가 시험(수정)" and b["timeLimitMin"] == 20 and b["required"] is False)
xq = f"/exams/{xe['examId']}/exam-questions"
q1 = check("exam question create", call("POST", xq, T["operator"], {"type": "MULTIPLE", "question": "2+2?", "choices": ["3", "4"], "answer": "2", "points": 10, "sortOrder": 1}), 201,
           lambda b: b["examQuestionId"])
check("exam question dup order", call("POST", xq, T["operator"], {"type": "SHORT", "question": "q", "choices": None, "answer": "a", "points": 10, "sortOrder": 1}), 400, code("COMMON_VALIDATION_FAILED"))
check("exam question bad", call("POST", xq, T["operator"], {"type": "MULTIPLE", "question": "q", "choices": ["1"], "answer": "1", "points": 10, "sortOrder": 2}), 400, code("COMMON_VALIDATION_FAILED"))
check("exam question update", call("PUT", xq + f"/{q1['examQuestionId']}", T["operator"], {"type": "SHORT", "question": "수도?", "choices": None, "answer": "서울", "points": 20, "sortOrder": 2}), 200,
      lambda b: b["type"] == "SHORT" and b["answer"] == "서울" and b["points"] == 20 and b["sortOrder"] == 2 and b["examId"] == xe["examId"])
check("exam questions staff", call("GET", xq, T["instructor"]), 200, lambda b: len(b) == 1 and b[0]["answer"] == "서울")
check("exam questions other instructor 404", call("GET", xq, T["instructor2"]), 404)
check("exam question delete", call("DELETE", xq + f"/{q1['examQuestionId']}", T["operator"]), 204)
check("exam delete", call("DELETE", f"/exams/{xe['examId']}", T["operator"]), 204)
svq = [{"type": "RATING", "question": "평점", "choices": None, "sortOrder": 1}, {"type": "CHOICE", "question": "선택", "choices": ["가", "나"], "sortOrder": 2}]
sbody = {"title": "추가 설문", "required": False, "openAt": iso(now - day), "closeAt": iso(now + 10 * day), "questions": svq}
xs = check("survey create by operator", call("POST", f"/classes/{cid}/surveys", T["operator"], sbody), 201, lambda b: b["surveyId"])
xs2 = check("survey create by survey manager", call("POST", f"/classes/{cid2}/surveys", T["survey"], sbody), 201)
check("survey create other operator 404", call("POST", f"/classes/{cid2}/surveys", T["operator"], sbody), 404)
check("survey create by instructor 403", call("POST", f"/classes/{cid}/surveys", T["instructor"], sbody), 403)
check("survey create dup order", call("POST", f"/classes/{cid}/surveys", T["operator"], dict(sbody, questions=[svq[0], dict(svq[1], sortOrder=1)])), 400, code("COMMON_VALIDATION_FAILED"))
check("survey update", call("PUT", f"/surveys/{xs['surveyId']}", T["operator"], dict(sbody, title="추가 설문(수정)", questions=svq[:1])), 200,
      lambda b: b["title"] == "추가 설문(수정)" and len(b["questions"]) == 1 and b["required"] is False and b["classId"] == cid)
check("survey update other operator 404", call("PUT", f"/surveys/{xs2['surveyId']}", T["operator"], sbody), 404)
check("survey questions staff", call("GET", f"/surveys/{xs['surveyId']}/survey-questions", T["survey"]), 200, lambda b: len(b) == 1 and b[0]["surveyId"] == xs["surveyId"])
check("survey delete", call("DELETE", f"/surveys/{xs['surveyId']}", T["operator"]), 204)
check("survey delete by survey manager", call("DELETE", f"/surveys/{xs2['surveyId']}", T["survey"]), 204)

section("진도")
lessons = check("lessons with url", call("GET", f"/classes/{cid}/lessons", T["learner1"]), 200, lambda b: b[0]["contentUrl"] == "/c/1.mp4")
check("progress list empty", call("GET", f"/enrollments/{eid}/lesson-progresses", T["learner1"]), 200,
      lambda b: len(b) == 2 and all(x["completed"] is False and x["watchedSec"] == 0 for x in b) and b[0]["title"] == "1차시")
check("progress by instructor 403", call("PUT", f"/enrollments/{eid}/lesson-progresses/{lessons[0]['id']}", T["instructor"], {"positionSec": 0, "playbackRate": 1.0}), 403)
check("progress other learner 404", call("PUT", f"/enrollments/{eid}/lesson-progresses/{lessons[0]['id']}", T["learner2"], {"positionSec": 0, "playbackRate": 1.0}), 404)
check("progress over duration", call("PUT", f"/enrollments/{eid}/lesson-progresses/{lessons[0]['id']}", T["learner1"], {"positionSec": 999, "playbackRate": 1.0}), 400, code("COMMON_VALIDATION_FAILED"))
for l in lessons:
    check("progress first", call("PUT", f"/enrollments/{eid}/lesson-progresses/{l['id']}", T["learner1"], {"positionSec": 0, "playbackRate": 1.0}), 200,
          lambda b: b["watchedSec"] == 0 and b["completed"] is False and b["lastPositionSec"] == 0)
time.sleep(5.3)
r = {}
for l in lessons:
    r = check("progress second", call("PUT", f"/enrollments/{eid}/lesson-progresses/{l['id']}", T["learner1"], {"positionSec": 10, "playbackRate": 2.0}), 200,
              lambda b: b["watchedSec"] == 10 and b["completed"] is True and b["lastPositionSec"] == 10)
check("progress rate 100", (200, r), 200, lambda b: float(b["progressRate"]) == 100.0)
check("progress list", call("GET", f"/enrollments/{eid}/lesson-progresses", T["learner1"]), 200,
      lambda b: all(x["completed"] and x["completedAt"] and x["watchedSec"] == 10 for x in b))
check("progress list other learner 404", call("GET", f"/enrollments/{eid}/lesson-progresses", T["learner2"]), 404)
check("enrollment progress persisted", call("GET", f"/enrollments/{eid}", T["learner1"]), 200,
      lambda b: float(b["progressRate"]) == 100.0 and b["completedLessons"] == 2 and b["status"] == "ENROLLED")
check("lesson with progress locked", call("DELETE", f"/classes/{cid}/lessons/{lessons[0]['id']}", T["operator"]), 400, code("COMMON_INVALID_STATE"))

section("과제")
a = check("assignments", call("GET", f"/classes/{cid}/assignments", T["learner1"]), 200,
          lambda b: len(b) == 1 and b[0]["mySubmission"] is None and b[0]["required"] is True and b[0]["dueAt"] and b[0]["maxScore"] == 100)
a = a[0] if a else {}
check("assignments not enrolled 404", call("GET", f"/classes/{cid}/assignments", T["learner2"]), 404)
check("assignments other instructor 404", call("GET", f"/classes/{cid}/assignments", T["instructor2"]), 404)
ap = f"/assignments/{a.get('id')}/submissions"
check("submit empty", call("POST", ap, T["learner1"], multipart={"enrollmentId": eid}), 400, code("COMMON_VALIDATION_FAILED"))
check("submit by other learner 404", call("POST", ap, T["learner2"], multipart={"enrollmentId": eid, "content": "내용"}), 404)
s = check("submit assignment", call("POST", ap, T["learner1"], multipart={"enrollmentId": eid, "content": "내용", "file": ("a.txt", b"hello")}), 201,
          lambda b: b["status"] == "SUBMITTED" and b["submittedAt"])
sid = s.get("submissionId")
check("submit again", call("POST", ap, T["learner1"], multipart={"enrollmentId": eid, "content": "내용"}), 400, code("ASSIGNMENT_ALREADY_SUBMITTED"))
check("submission get", call("GET", f"{ap}/{sid}", T["learner1"]), 200,
      lambda b: b["content"] == "내용" and b["fileName"] == "a.txt" and b["fileUrl"] and b["versionNo"] == 1 and b["score"] is None and b["assignmentId"] == a["id"])
check("submission other learner 404", call("GET", f"{ap}/{sid}", T["learner2"]), 404)
check("submission other instructor 404", call("GET", f"{ap}/{sid}", T["instructor2"]), 404)
check("my submission in list", call("GET", f"/classes/{cid}/assignments", T["learner1"]), 200,
      lambda b: b[0]["mySubmission"]["submissionId"] == sid and b[0]["mySubmission"]["status"] == "SUBMITTED" and b[0]["submissionCount"] == 1)
check("resubmit before grading overwrites", call("PUT", f"{ap}/{sid}", T["learner1"], multipart={"content": "내용2", "file": ("b.txt", b"hello2")}), 200,
      lambda b: b["versionNo"] == 1 and b["content"] == "내용2" and b["fileName"] == "b.txt")
check("grade by operator 403", call("POST", f"{ap}/{sid}/grade", T["operator"], {"score": 10}), 403)
check("grade other instructor 404", call("POST", f"{ap}/{sid}/grade", T["instructor2"], {"score": 10}), 404)
check("grade over max", call("POST", f"{ap}/{sid}/grade", T["instructor"], {"score": 101}), 400, code("COMMON_VALIDATION_FAILED"))
check("reject submission", call("POST", f"{ap}/{sid}/grade", T["instructor"], {"score": 0, "feedback": "다시", "status": "REJECTED"}), 200,
      lambda b: b["status"] == "REJECTED" and b["score"] == 0 and b["gradedAt"] and b["submissionId"] == sid)
check("rejected not counted", call("GET", f"/enrollments/{eid}", T["learner1"]), 200, lambda b: b["assignmentDone"] == 0)
check("resubmit other learner 404", call("PUT", f"{ap}/{sid}", T["learner2"], multipart={"content": "수정본"}), 404)
check("resubmit", call("PUT", f"{ap}/{sid}", T["learner1"], multipart={"content": "수정본"}), 200,
      lambda b: b["versionNo"] == 2 and b["status"] == "SUBMITTED" and b["fileName"] is None and b["score"] is None and b["feedback"] is None and b["gradedAt"] is None)
check("histories", call("GET", f"{ap}/{sid}/submission-histories?page=0&size=5", T["learner1"]), 200,
      lambda b: paged(b) and b["totalElements"] == 1 and b["items"][0]["versionNo"] == 1 and b["items"][0]["status"] == "REJECTED"
      and b["items"][0]["feedback"] == "다시" and b["items"][0]["fileName"] == "b.txt" and b["items"][0]["archivedAt"])
check("histories other learner 404", call("GET", f"{ap}/{sid}/submission-histories", T["learner2"]), 404)
check("grade", call("POST", f"{ap}/{sid}/grade", T["instructor"], {"score": 90, "feedback": "좋음"}), 200, lambda b: b["status"] == "GRADED" and b["score"] == 90)
check("grade persisted", call("GET", f"{ap}/{sid}", T["instructor"]), 200, lambda b: b["status"] == "GRADED" and b["score"] == 90 and b["feedback"] == "좋음" and b["gradedAt"])
check("submission list", call("GET", f"{ap}?page=0&size=5&sort=submittedAt,desc&keyword=학습&status=GRADED", T["instructor"]), 200,
      lambda b: paged(b) and b["totalElements"] == 1 and b["items"][0]["userName"] == "학습자일" and b["items"][0]["enrollmentId"] == eid and b["items"][0]["versionNo"] == 2)
check("submission list status none", call("GET", f"{ap}?status=REJECTED&sort=submittedAt,asc", T["manager"]), 200, lambda b: b["totalElements"] == 0)
check("submission list by learner 404", call("GET", ap, T["learner1"]), 404)
check("submission list other operator 404", call("GET", ap, T["operator2"]), 404)
check("submission export", call("GET", f"{ap}/export?format=csv", T["manager"], raw=True), 200, lambda b: "학습자일" in b)
check("assignment with submission locked", call("DELETE", f"/assignments/{a.get('id')}", T["operator"]), 400, code("COMMON_INVALID_STATE"))
check("assignment maxScore locked", call("PUT", f"/assignments/{a.get('id')}", T["operator"], {"title": a.get("title"), "description": "설명", "dueAt": a.get("dueAt"), "maxScore": 10, "required": True}),
      400, code("COMMON_INVALID_STATE"))

section("시험")
x = check("exams", call("GET", f"/classes/{cid}/exams", T["learner1"]), 200,
          lambda b: len(b) == 1 and b[0]["myAttempt"]["canAttempt"] is True and b[0]["myAttempt"]["attemptCount"] == 0 and b[0]["myAttempt"]["bestScore"] is None
          and b[0]["required"] is True and b[0]["maxAttempts"] == 2)
x = x[0] if x else {}
xid = x.get("id")
check("exams not enrolled 404", call("GET", f"/classes/{cid}/exams", T["learner2"]), 404)
check("exam questions by learner 404", call("GET", f"/exams/{xid}/exam-questions", T["learner1"]), 404)
check("exam questions by manager", call("GET", f"/exams/{xid}/exam-questions", T["manager"]), 200, lambda b: len(b) == 2 and b[0]["answer"] == "2" and b[0]["choices"] == ["1", "2", "3"])
check("start by other learner 404", call("POST", f"/exams/{xid}/exam-attempts", T["learner2"], {"enrollmentId": eid}), 404)
check("start by operator 403", call("POST", f"/exams/{xid}/exam-attempts", T["operator"], {"enrollmentId": eid}), 403)
at = check("start attempt", call("POST", f"/exams/{xid}/exam-attempts", T["learner1"], {"enrollmentId": eid}), 201,
           lambda b: len(b["questions"]) == 2 and "answer" not in b["questions"][0] and b["status"] == "IN_PROGRESS" and b["attemptNo"] == 1
           and b["expiresAt"] and b["userName"] == "학습자일" and b["questions"][0]["choices"] == ["1", "2", "3"] and b["score"] is None)
aid = at.get("id")
check("start again invalid", call("POST", f"/exams/{xid}/exam-attempts", T["learner1"], {"enrollmentId": eid}), 400, code("COMMON_INVALID_STATE"))
q1, q2 = (at.get("questions") or [{}, {}])[:2]
check("answer 1", call("PUT", f"/exam-attempts/{aid}/exam-answers/{q1.get('id')}", T["learner1"], {"answerText": "1"}), 204)
check("answer 1 overwrite", call("PUT", f"/exam-attempts/{aid}/exam-answers/{q1.get('id')}", T["learner1"], {"answerText": "2"}), 204)
check("answer 1 bad", call("PUT", f"/exam-attempts/{aid}/exam-answers/{q1.get('id')}", T["learner1"], {"answerText": "9"}), 400, code("COMMON_VALIDATION_FAILED"))
check("answer other learner 404", call("PUT", f"/exam-attempts/{aid}/exam-answers/{q1.get('id')}", T["learner2"], {"answerText": "2"}), 404)
check("answer 2", call("PUT", f"/exam-attempts/{aid}/exam-answers/{q2.get('id')}", T["learner1"], {"answerText": "서술 답"}), 204)
check("attempt get", call("GET", f"/exam-attempts/{aid}", T["learner1"]), 200,
      lambda b: len(b["savedAnswers"]) == 2 and len(b["questions"]) == 2 and "answer" not in b["questions"][0]
      and {s["examQuestionId"]: s["answerText"] for s in b["savedAnswers"]}[q1["id"]] == "2")
check("attempt other 404", call("GET", f"/exam-attempts/{aid}", T["learner2"]), 404)
check("grade before submit", call("GET", f"/exams/{xid}/exam-answers?graded=false", T["instructor"]), 200, lambda b: b["totalElements"] == 0)
check("submit other learner 404", call("POST", f"/exam-attempts/{aid}/submit", T["learner2"]), 404)
check("submit attempt", call("POST", f"/exam-attempts/{aid}/submit", T["learner1"]), 200,
      lambda b: b["status"] == "SUBMITTED" and b["score"] is None and b["passed"] is None and b["examAttemptId"] == aid)
check("submit attempt again", call("POST", f"/exam-attempts/{aid}/submit", T["learner1"]), 400, code("COMMON_INVALID_STATE"))
check("answer after submit", call("PUT", f"/exam-attempts/{aid}/exam-answers/{q1.get('id')}", T["learner1"], {"answerText": "1"}), 400, code("COMMON_INVALID_STATE"))
ea = check("essay answers", call("GET", f"/exams/{xid}/exam-answers?graded=false&page=0&size=5&sort=answeredAt,asc", T["instructor"]), 200,
           lambda b: paged(b) and b["totalElements"] == 1 and b["items"][0]["userName"] == "학습자일" and b["items"][0]["answerText"] == "서술 답"
           and b["items"][0]["points"] == 50 and b["items"][0]["score"] is None and b["items"][0]["examAttemptId"] == aid)
ea = (ea.get("items") or [{}])[0]
check("essay answers graded none", call("GET", f"/exams/{xid}/exam-answers?graded=true&sort=answeredAt,desc", T["operator"]), 200, lambda b: b["totalElements"] == 0)
check("essay answers by learner 403", call("GET", f"/exams/{xid}/exam-answers", T["learner1"]), 403)
check("essay answers other instructor 404", call("GET", f"/exams/{xid}/exam-answers", T["instructor2"]), 404)
check("exam list staff ungraded", call("GET", f"/classes/{cid}/exams", T["instructor"]), 200, lambda b: b[0]["ungradedAnswerCount"] == 1 and b[0]["myAttempt"] is None)
check("grade essay by operator 403", call("POST", f"/exam-answers/{ea.get('examAnswerId')}/grade", T["operator"], {"score": 40}), 403)
check("grade essay other instructor 404", call("POST", f"/exam-answers/{ea.get('examAnswerId')}/grade", T["instructor2"], {"score": 40}), 404)
check("grade essay over points", call("POST", f"/exam-answers/{ea.get('examAnswerId')}/grade", T["instructor"], {"score": 51}), 400, code("COMMON_VALIDATION_FAILED"))
check("grade essay", call("POST", f"/exam-answers/{ea.get('examAnswerId')}/grade", T["instructor"], {"score": 40, "feedback": "굿"}), 200,
      lambda b: b["attemptScore"] == 90 and b["attemptStatus"] == "GRADED" and b["score"] == 40 and b["examAnswerId"] == ea["examAnswerId"])
check("result", call("GET", f"/exam-attempts/{aid}/result", T["learner1"]), 200,
      lambda b: b["passed"] is True and b["score"] == 90 and b["attemptNo"] == 1 and b["submittedAt"] and len(b["answers"]) == 2
      and b["answers"][0]["correct"] is True and b["answers"][0]["score"] == 50 and b["answers"][1]["feedback"] == "굿" and b["answers"][1]["score"] == 40)
check("result by instructor", call("GET", f"/exam-attempts/{aid}/result", T["instructor"]), 200, lambda b: b["score"] == 90)
check("result other learner 404", call("GET", f"/exam-attempts/{aid}/result", T["learner2"]), 404)
check("result other instructor 404", call("GET", f"/exam-attempts/{aid}/result", T["instructor2"]), 404)
check("my attempt in list", call("GET", f"/classes/{cid}/exams", T["learner1"]), 200,
      lambda b: b[0]["myAttempt"]["attemptCount"] == 1 and b[0]["myAttempt"]["bestScore"] == 90 and b[0]["myAttempt"]["passed"] is True
      and b[0]["myAttempt"]["canAttempt"] is True)
check("attempts list", call("GET", f"/exams/{xid}/exam-attempts?page=0&size=5&sort=score,desc&keyword=학습&status=GRADED", T["operator"]), 200,
      lambda b: paged(b) and b["totalElements"] == 1 and b["items"][0]["userName"] == "학습자일" and b["items"][0]["score"] == 90 and b["items"][0]["passed"] is True
      and b["items"][0].get("questions") is None)
check("attempts list sort submittedAt", call("GET", f"/exams/{xid}/exam-attempts?sort=submittedAt,asc&status=IN_PROGRESS", T["manager"]), 200, lambda b: b["totalElements"] == 0)
check("attempts list by learner 404", call("GET", f"/exams/{xid}/exam-attempts", T["learner1"]), 404)
check("attempts list other operator 404", call("GET", f"/exams/{xid}/exam-attempts", T["operator2"]), 404)
check("attempt export", call("GET", f"/exams/{xid}/exam-attempts/export?format=csv", T["instructor"], raw=True), 200, lambda b: "학습자일" in b)
check("answers export", call("GET", f"/exams/{xid}/exam-answers/export?format=csv", T["instructor"], raw=True), 200, lambda b: "서술 답" in b)
xbody = {"title": "t", "timeLimitMin": 10, "passScore": 60, "maxAttempts": 2, "required": True, "openAt": x.get("openAt"), "closeAt": x.get("closeAt")}
check("exam update locked", call("PUT", f"/exams/{xid}", T["operator"], xbody), 400, code("COMMON_INVALID_STATE"))
check("exam update title only", call("PUT", f"/exams/{xid}", T["operator"], dict(xbody, title="시험(수정)", timeLimitMin=30)), 200, lambda b: b["title"] == "시험(수정)")
check("exam delete locked", call("DELETE", f"/exams/{xid}", T["operator"]), 400, code("COMMON_INVALID_STATE"))
check("exam question add locked", call("POST", f"/exams/{xid}/exam-questions", T["operator"], {"type": "ESSAY", "question": "q", "choices": None, "answer": None, "points": 10, "sortOrder": 9}),
      400, code("COMMON_INVALID_STATE"))

section("설문")
check("not completed yet", call("GET", f"/enrollments/{eid}", T["learner1"]), 200,
      lambda b: b["status"] == "ENROLLED" and b["assignmentDone"] == 1 and b["examPassed"] == 1 and b["surveyDone"] == 0 and b["completed"] is False)
sv = check("surveys", call("GET", f"/classes/{cid}/surveys", T["learner1"]), 200,
           lambda b: len(b) == 1 and b[0]["submitted"] is False and b[0]["required"] is True and b[0]["responseCount"] == 0 and b[0]["openAt"])
sv = sv[0] if sv else {}
svid = sv.get("id")
check("surveys not enrolled 404", call("GET", f"/classes/{cid}/surveys", T["learner2"]), 404)
check("surveys other operator 404", call("GET", f"/classes/{cid}/surveys", T["operator2"]), 404)
sq = check("survey questions", call("GET", f"/surveys/{svid}/survey-questions", T["learner1"]), 200,
           lambda b: len(b) == 3 and b[1]["choices"] == ["예", "아니오"] and [q["type"] for q in b] == ["RATING", "CHOICE", "TEXT"])
sq = sq if len(sq) == 3 else [{}, {}, {}]
check("survey questions not enrolled 404", call("GET", f"/surveys/{svid}/survey-questions", T["learner2"]), 404)
ans = [{"surveyQuestionId": sq[0].get("id"), "ratingValue": 5, "textValue": None}, {"surveyQuestionId": sq[1].get("id"), "ratingValue": None, "textValue": "예"},
       {"surveyQuestionId": sq[2].get("id"), "ratingValue": None, "textValue": "좋아요"}]
check("respond missing", call("POST", f"/surveys/{svid}/survey-responses", T["learner1"], {"enrollmentId": eid, "answers": ans[:2]}), 400, code("COMMON_VALIDATION_FAILED"))
check("respond bad rating", call("POST", f"/surveys/{svid}/survey-responses", T["learner1"], {"enrollmentId": eid, "answers": [dict(ans[0], ratingValue=9)] + ans[1:]}), 400,
      code("COMMON_VALIDATION_FAILED"))
check("respond bad choice", call("POST", f"/surveys/{svid}/survey-responses", T["learner1"], {"enrollmentId": eid, "answers": [ans[0], dict(ans[1], textValue="모름"), ans[2]]}), 400,
      code("COMMON_VALIDATION_FAILED"))
check("respond other learner 404", call("POST", f"/surveys/{svid}/survey-responses", T["learner2"], {"enrollmentId": eid, "answers": ans}), 404)
check("respond", call("POST", f"/surveys/{svid}/survey-responses", T["learner1"], {"enrollmentId": eid, "answers": ans}), 201, lambda b: b["surveyResponseId"] and b["submittedAt"])
check("completed", call("GET", f"/enrollments/{eid}", T["learner1"]), 200,
      lambda b: b["status"] == "COMPLETED" and b["completed"] is True and b["surveyDone"] == 1 and b["canCancel"] is False)
check("respond again", call("POST", f"/surveys/{svid}/survey-responses", T["learner1"], {"enrollmentId": eid, "answers": ans}), 400, lambda b: b["code"] in ("SURVEY_ALREADY_SUBMITTED", "ENROLLMENT_NOT_ENROLLED"))
check("surveys submitted", call("GET", f"/classes/{cid}/surveys", T["learner1"]), 200, lambda b: b[0]["submitted"] is True and b[0]["responseCount"] == 1)
check("summary by manager 403", call("GET", f"/surveys/{svid}/survey-responses/summary", T["manager"]), 403)
check("summary by instructor 403", call("GET", f"/surveys/{svid}/survey-responses/summary", T["instructor"]), 403)
check("summary other operator 404", call("GET", f"/surveys/{svid}/survey-responses/summary", T["operator2"]), 404)
check("summary", call("GET", f"/surveys/{svid}/survey-responses/summary", T["survey"]), 200,
      lambda b: b["responseCount"] == 1 and b["questions"][0]["average"] == 5.0 and b["questions"][0]["type"] == "RATING"
      and b["questions"][1]["distribution"]["예"] == 1 and b["questions"][2]["textAnswers"] == ["좋아요"] and "userId" not in json.dumps(b))
check("summary by operator", call("GET", f"/surveys/{svid}/survey-responses/summary", T["operator"]), 200, lambda b: b["responseCount"] == 1)
check("survey export", call("GET", f"/surveys/{svid}/survey-responses/summary/export?format=csv", T["operator"], raw=True), 200, lambda b: "좋아요" in b and "learner1" not in b)
sub = {"title": sv.get("title"), "required": True, "openAt": sv.get("openAt"), "closeAt": sv.get("closeAt")}
check("survey with response question change", call("PUT", f"/surveys/{svid}", T["operator"], dict(sub, questions=svq)), 400, code("COMMON_INVALID_STATE"))
check("survey with response delete", call("DELETE", f"/surveys/{svid}", T["survey"]), 400, code("COMMON_INVALID_STATE"))
check("completed list", call("GET", f"/classes/{cid}/enrollments?completed=true&status=COMPLETED&sort=progressRate,desc", T["operator"]), 200,
      lambda b: b["totalElements"] == 1 and b["items"][0]["completed"] is True and float(b["items"][0]["progressRate"]) == 100.0)
# 수료한 수강 건은 활성 신청이 아니므로 applyStatus=APPLIED로는 조회되지 않고 myEnrollmentStatus로 확인한다
check("class list applied excludes completed", call("GET", "/classes?applyStatus=APPLIED", T["learner1"]), 200, lambda b: b["totalElements"] == 0)
check("class my status completed", call("GET", f"/classes/{cid}", T["learner1"]), 200, lambda b: b["myEnrollmentStatus"] == "COMPLETED" and b["applyStatus"] != "APPLIED")
check("enrollment export", call("GET", f"/classes/{cid}/enrollments/export?format=csv", T["operator"], raw=True), 200, lambda b: "learner1@example.com" in b)
check("enrollment export by learner 403", call("GET", f"/classes/{cid}/enrollments/export?format=csv", T["learner1"], raw=True), 403)
check("progress export", call("GET", f"/classes/{cid}/lesson-progresses/export?format=csv", T["instructor"], raw=True), 200, lambda b: "1차시" in b)
check("progress export other instructor 404", call("GET", f"/classes/{cid}/lesson-progresses/export?format=csv", T["instructor2"], raw=True), 404)
check("class export", call("GET", "/classes/export?format=csv&keyword=자바", T["manager"], raw=True), 200, lambda b: "자바 기초 1차" in b and "자바 기초 2차" in b)
check("class export operator scope", call("GET", "/classes/export?format=csv", T["operator"], raw=True), 200, lambda b: "자바 기초 1차" in b and "자바 기초 2차" not in b)

section("공지")
nb = {"title": "전체 공지", "content": "내용", "type": "GENERAL", "classId": None, "pinned": True, "popup": True, "startAt": iso(now - datetime.timedelta(minutes=1)), "endAt": None}
nub = {k: v for k, v in nb.items() if k != "classId"}
check("global notice by operator 403", call("POST", "/notices", T["operator"], nb), 403, code("NOTICE_CREATE_FORBIDDEN"))
check("notice by learner 403", call("POST", "/notices", T["learner1"], nb), 403)
check("notice bad period", call("POST", "/notices", T["notice"], dict(nb, endAt=iso(now - day))), 400, code("COMMON_VALIDATION_FAILED"))
n1 = check("notice create", call("POST", "/notices", T["notice"], nb), 201,
           lambda b: b["status"] == "DRAFT" and b["pinned"] is True and b["popup"] is True and b["authorId"] == uid["notice"] and b["classId"] is None)
n2 = check("class notice by operator", call("POST", "/notices", T["operator"], dict(nb, title="차수 공지", classId=cid, pinned=False)), 201,
           lambda b: b["classId"] == cid and b["pinned"] is False)
check("class2 notice by operator 403", call("POST", "/notices", T["operator"], dict(nb, classId=cid2)), 403,
      lambda b: b["code"] == "NOTICE_CREATE_FORBIDDEN" and b["details"]["classId"] == cid2)
nocls = str(uuid.uuid4())
check("missing class notice by operator 403", call("POST", "/notices", T["operator"], dict(nb, classId=nocls)), 403,
      lambda b: b["code"] == "NOTICE_CREATE_FORBIDDEN" and b["details"]["classId"] == nocls)
check("notice missing class 400", call("POST", "/notices", T["notice"], dict(nb, classId=str(uuid.uuid4()))), 400, code("COMMON_VALIDATION_FAILED"))
check("draft invisible", call("GET", "/published-notices", T["learner1"]), 200, lambda b: b["totalElements"] == 0)
check("draft read 404", call("POST", f"/notices/{n1.get('id')}/notice-reads", T["learner1"]), 404)
check("publish other operator 404", call("POST", f"/notices/{n2.get('id')}/publish", T["operator2"]), 404)
check("publish global by operator 404", call("POST", f"/notices/{n1.get('id')}/publish", T["operator"]), 404,
      lambda b: b["details"]["noticeId"] == n1["id"])
check("publish 1", call("POST", f"/notices/{n1.get('id')}/publish", T["notice"]), 204)
check("publish 1 again", call("POST", f"/notices/{n1.get('id')}/publish", T["notice"]), 400,
      lambda b: b["code"] == "NOTICE_NOT_DRAFT" and b["details"] == {"noticeId": n1["id"], "status": "PUBLISHED"})
check("publish 2", call("POST", f"/notices/{n2.get('id')}/publish", T["operator"]), 204)
check("published learner1", call("GET", "/published-notices", T["learner1"]), 200,
      lambda b: b["totalElements"] == 2 and b["items"][0]["title"] == "전체 공지" and b["items"][0]["read"] is False and b["items"][0]["popup"] is True
      and b["items"][0]["classTitle"] is None and b["items"][1]["classTitle"] == "자바 기초 1차" and b["items"][1]["classId"] == cid)
check("published learner2", call("GET", "/published-notices", T["learner2"]), 200, lambda b: b["totalElements"] == 1)
check("published paged", call("GET", "/published-notices?page=0&size=5&sort=startAt,desc&keyword=공지", T["learner1"]), 200, lambda b: paged(b) and b["totalElements"] == 2)
check("published by class", call("GET", f"/published-notices?classId={cid}&page=0&size=1&sort=startAt,asc&keyword=차수", T["learner1"]), 200,
      lambda b: b["totalElements"] == 1 and b["items"][0]["title"] == "차수 공지")
check("published by operator", call("GET", "/published-notices", T["operator"]), 200,
      lambda b: [x["title"] for x in b["items"]] == ["전체 공지", "차수 공지"])
check("published by instructor", call("GET", "/published-notices", T["instructor"]), 200, lambda b: b["totalElements"] == 2)
check("published by other operator", call("GET", "/published-notices", T["operator2"]), 200, lambda b: [x["title"] for x in b["items"]] == ["전체 공지"])
check("published by course manager 403", call("GET", "/published-notices", T["manager"]), 403)
check("read", call("POST", f"/notices/{n1.get('id')}/notice-reads", T["learner1"]), 204)
check("read again", call("POST", f"/notices/{n1.get('id')}/notice-reads", T["learner1"]), 204)
check("detail read", call("GET", f"/published-notices/{n1.get('id')}", T["learner1"]), 200, lambda b: b["read"] is True and b["content"] == "내용")
check("list read flag", call("GET", "/published-notices", T["learner1"]), 200, lambda b: b["items"][0]["read"] is True and b["items"][1]["read"] is False)
check("class notice hidden", call("GET", f"/published-notices/{n2.get('id')}", T["learner2"]), 404)
check("class notice read hidden", call("POST", f"/notices/{n2.get('id')}/notice-reads", T["learner2"]), 404)
check("update reset", call("PUT", f"/notices/{n1.get('id')}", T["notice"], dict(nub, title="전체 공지(수정)", resetReadStatus=True)), 200,
      lambda b: b["title"].endswith("(수정)") and b["status"] == "PUBLISHED")
check("unread again", call("GET", f"/published-notices/{n1.get('id')}", T["learner1"]), 200, lambda b: b["read"] is False and b["title"].endswith("(수정)"))
check("update global by operator 404", call("PUT", f"/notices/{n1.get('id')}", T["operator"], nub), 404)
check("update class notice by operator", call("PUT", f"/notices/{n2.get('id')}", T["operator"], dict(nub, title="차수 공지", pinned=False, popup=False)), 200,
      lambda b: b["popup"] is False and b["classId"] == cid)
check("operator notice list", call("GET", "/notices", T["operator"]), 200, lambda b: b["totalElements"] == 1 and b["items"][0]["classId"] == cid)
check("notice list paged", call("GET", f"/notices?page=0&size=5&sort=createdAt,desc&keyword=공지&status=PUBLISHED&type=GENERAL&from={today - day}&to={today + day}", T["notice"]), 200,
      lambda b: paged(b) and b["totalElements"] == 2 and "updatedAt" in b["items"][0] and "createdAt" in b["items"][0])
check("notice list by class", call("GET", f"/notices?classId={cid}&sort=createdAt,desc&page=0&size=1", T["notice"]), 200, lambda b: b["totalElements"] == 1)
check("notice list by status and type", call("GET", "/notices?status=ARCHIVED&type=URGENT", T["notice"]), 200, lambda b: b["totalElements"] == 0)
check("notice list bad sort", call("GET", "/notices?sort=updatedAt,desc", T["notice"]), 400, reason("sort", "COMMON_SORT_NOT_ALLOWED"))
check("notice list bad range", call("GET", f"/notices?from={today}&to={today - day}", T["notice"]), 400, reason("to", "COMMON_ORDERED"))
check("notice list by learner empty", call("GET", "/notices", T["learner1"]), 200, lambda b: b["totalElements"] == 0)
check("notice detail by learner 404", call("GET", f"/notices/{n2.get('id')}", T["learner1"]), 404)
check("notice detail", call("GET", f"/notices/{n1.get('id')}", T["notice"]), 200, lambda b: b["status"] == "PUBLISHED" and b["title"].endswith("(수정)"))
check("operator global notice 404", call("GET", f"/notices/{n1.get('id')}", T["operator"]), 404)
check("histories", call("GET", f"/notices/{n1.get('id')}/notice-histories?page=0&size=5", T["notice"]), 200,
      lambda b: paged(b) and [x["action"] for x in b["items"]] == ["UPDATE", "PUBLISH"] and b["items"][0]["readReset"] is True
      and b["items"][0]["beforeData"]["title"] == "전체 공지" and b["items"][0]["beforeData"]["status"] == "PUBLISHED"
      and b["items"][1]["beforeData"]["status"] == "DRAFT" and b["items"][1]["readReset"] is False
      and b["items"][0]["editorName"] == "공지관리자" and b["items"][0]["noticeId"] == n1["id"])
check("histories by operator 404", call("GET", f"/notices/{n1.get('id')}/notice-histories", T["operator"]), 404)
check("archive", call("POST", f"/notices/{n1.get('id')}/archive", T["notice"]), 204)
check("archive again", call("POST", f"/notices/{n1.get('id')}/archive", T["notice"]), 400,
      lambda b: b["code"] == "NOTICE_ALREADY_ARCHIVED" and b["details"] == {"noticeId": n1["id"]})
check("archived update", call("PUT", f"/notices/{n1.get('id')}", T["notice"], nub), 400, code("COMMON_INVALID_STATE"))
check("archived publish", call("POST", f"/notices/{n1.get('id')}/publish", T["notice"]), 400, code("NOTICE_NOT_DRAFT"))
check("history after archive", call("GET", f"/notices/{n1.get('id')}/notice-histories", T["notice"]), 200,
      lambda b: [x["action"] for x in b["items"]] == ["ARCHIVE", "UPDATE", "PUBLISH"])
check("archived invisible", call("GET", "/published-notices", T["learner1"]), 200, lambda b: b["totalElements"] == 1)
check("archived detail 404", call("GET", f"/published-notices/{n1.get('id')}", T["learner1"]), 404)

# 삭제(㊱): 작성 중인 공지만 삭제한다. 수정 이력도 함께 삭제한다
d1 = check("draft to delete", call("POST", "/notices", T["operator"], dict(nb, title="삭제할 공지", classId=cid)), 201)
dn = f"/notices/{d1.get('id')}"
check("draft update", call("PUT", dn, T["operator"], dict(nub, title="삭제할 공지(수정)")), 200, lambda b: b["title"].endswith("(수정)") and b["status"] == "DRAFT")
check("draft history", call("GET", dn + "/notice-histories", T["operator"]), 200, lambda b: [x["action"] for x in b["items"]] == ["UPDATE"])
check("draft delete by learner 403", call("DELETE", dn, T["learner1"]), 403, lambda b: b["details"]["permission"] == "notice:delete")
check("draft delete other operator 404", call("DELETE", dn, T["operator2"]), 404, lambda b: b["details"] == {"noticeId": d1["id"]})
check("draft delete", call("DELETE", dn, T["operator"]), 204)
check("deleted notice 404", call("GET", dn, T["operator"]), 404, lambda b: b["details"] == {"noticeId": d1["id"]})
check("deleted notice not in list", call("GET", "/notices?keyword=삭제할", T["notice"]), 200, lambda b: b["totalElements"] == 0)
check("delete again 404", call("DELETE", dn, T["operator"]), 404)
check("published delete", call("DELETE", f"/notices/{n2.get('id')}", T["operator"]), 400,
      lambda b: b["code"] == "NOTICE_NOT_DRAFT" and b["details"] == {"noticeId": n2["id"], "status": "PUBLISHED"})
check("archived delete", call("DELETE", f"/notices/{n1.get('id')}", T["notice"]), 400,
      lambda b: b["code"] == "NOTICE_NOT_DRAFT" and b["details"]["status"] == "ARCHIVED")
check("global notice delete by operator 404", call("DELETE", f"/notices/{n1.get('id')}", T["operator"]), 404)
check("published kept after delete attempt", call("GET", f"/published-notices/{n2.get('id')}", T["learner1"]), 200)

section("기타")
check("no token 401", call("GET", "/classes"), 401, code("COMMON_UNAUTHENTICATED"))
check("bad token 401", call("GET", "/classes", "abc.def.ghi"), 401)
check("login wrong password 401", call("POST", "/auth/login", body={"email": "learner1@example.com", "password": "wrong-" + uuid.uuid4().hex}), 401)
check("login mixed case email", call("POST", "/auth/login", body={"email": "Learner1@Example.COM", "password": PW}), 200,
      lambda b: bool(b["accessToken"]))
check("login system account 401", call("POST", "/auth/login", body={"email": "system@example.com", "password": PW}), 401,
      code("COMMON_UNAUTHENTICATED"))
check("bad uuid 400", call("GET", "/classes/abc", T["manager"]), 400, code("COMMON_VALIDATION_FAILED"))
check("unknown class 404", call("GET", f"/classes/{uuid.uuid4()}", T["manager"]), 404, code("COMMON_NOT_FOUND"))
check("bad json 400", call("POST", "/classes", T["manager"], body="x"), 400, code("COMMON_VALIDATION_FAILED"))
check("close by manager 403", call("POST", f"/classes/{cid}/close", T["manager"]), 403)
check("close", call("POST", f"/classes/{cid}/close", T["operator"]), 200, lambda b: b["status"] == "CLOSED" and b["classId"] == cid and "warnings" in b)
check("close again", call("POST", f"/classes/{cid}/close", T["operator"]), 400, code("COMMON_INVALID_STATE"))
check("apply closed", call("POST", f"/classes/{cid}/enrollments", T["learner2"]), 400, code("ENROLLMENT_APPLY_PERIOD_CLOSED"))
check("closed class update", call("PUT", f"/classes/{cid}", T["operator"], dict(ubody, minProgressRate=50)), 400, code("COMMON_INVALID_STATE"))
check("closed class lesson add", call("POST", f"/classes/{cid}/lessons", T["operator"], {"title": "x", "sortOrder": 9, "durationSec": 10, "contentUrl": None}), 400, code("COMMON_INVALID_STATE"))
check("learner sees closed", call("GET", "/classes?status=CLOSED&applyStatus=CLOSED", T["learner2"]), 200, lambda b: b["totalElements"] == 1)
check("deprecate by manager 403", call("POST", f"/courses/{mid}/deprecate", T["manager"]), 403)
check("deprecate", call("POST", f"/courses/{mid}/deprecate", T["devmanager"]), 200, lambda b: b["status"] == "DEPRECATED")
check("deprecate again", call("POST", f"/courses/{mid}/deprecate", T["devmanager"]), 400, code("COMMON_INVALID_STATE"))
check("deprecated update", call("PUT", f"/courses/{mid}", T["devmanager"], {"title": "x", "objective": None, "description": None, "defaultMinProgressRate": 50}), 400, code("COMMON_INVALID_STATE"))
check("create on deprecated", call("POST", "/classes", T["manager"], cbody), 400, code("COMMON_INVALID_STATE"))
check("revision of deprecated", call("POST", "/course-dev-projects", T["developer"],
                                    {"title": "x", "course": {"code": "JAVA_BASIC", "title": "x", "objective": None, "description": None}, "targetCourseId": mid}), 400, code("COMMON_INVALID_STATE"))
check("course list deprecated", call("GET", "/courses?status=DEPRECATED&sort=publishedAt,desc", T["manager"]), 200, lambda b: b["totalElements"] == 1 and b["items"][0]["id"] == mid)
c3 = check("class on version 2", call("POST", "/classes", T["manager"], dict(cbody, courseId=m2.get("id"), cohortName="3차", title="자바 기초 3차")), 201,
      lambda b: b["courseVersion"] == 2 and float(b["minProgressRate"]) == 80.0 and b["copied"]["lessons"] == 2)

section("가져오기 commit")
check("lesson import commit with error", call("POST", f"/classes/{c3.get('id')}/lessons/import", T["operator"], multipart={
    "mode": "commit", "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,3,60,\n중복,1,60,\n")}), 400, code("COMMON_VALIDATION_FAILED"))
check("lesson import commit", call("POST", f"/classes/{c3.get('id')}/lessons/import", T["operator"], multipart={
    "mode": "commit", "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가 차시,3,60,/c/x.mp4\n")}), 200,
      lambda b: b["mode"] == "commit" and b["createdCount"] == 1 and b["errorRows"] == 0)
check("lesson import committed", call("GET", f"/classes/{c3.get('id')}/lessons", T["operator"]), 200, lambda b: len(b) == 3 and b[2]["title"] == "추가 차시")
check("lesson import bad mode", call("POST", f"/classes/{c3.get('id')}/lessons/import", T["operator"], multipart={
    "mode": "save", "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,4,60,\n")}), 400, code("COMMON_VALIDATION_FAILED"))
check("lesson import not csv", call("POST", f"/classes/{c3.get('id')}/lessons/import", T["operator"], multipart={"file": csv_file("l.txt", "title\n")}), 400, code("COMMON_VALIDATION_FAILED"))
check("lesson import on open class", call("POST", f"/classes/{cid2}/lessons/import", T["operator2"], multipart={
    "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n추가,3,60,\n")}), 400, code("COMMON_INVALID_STATE"))
check("users import commit", call("POST", "/users/import", T["admin"], multipart={
    "mode": "commit", "file": csv_file("u.csv", f"email,name,initialPassword\nimp1@example.com,가져오기일,{NEW_PW}\nimp2@example.com,가져오기이,{NEW_PW}\n")}), 200,
      lambda b: b["createdCount"] == 2)
imp = check("users imported", call("GET", "/users?keyword=imp&sort=name,asc", T["admin"]), 200,
            lambda b: b["totalElements"] == 2 and all([r["code"] for r in u["roles"]] == ["LEARNER"] for u in b["items"]))
p3 = check("project3 create", call("POST", "/course-dev-projects", T["developer"],
                                   {"title": "가져오기 프로젝트", "course": {"code": "IMPORT_01", "title": "가져오기", "objective": None, "description": None}, "targetCourseId": None}), 201)
pp3 = f"/course-dev-projects/{p3.get('id')}"
check("dev lessons import commit", call("POST", pp3 + "/dev-lessons/import", T["developer"], multipart={
    "mode": "commit", "file": csv_file("l.csv", "title,sortOrder,durationSec,contentUrl\n가,1,60,/c/a.mp4\n나,2,90,\n")}), 200, lambda b: b["createdCount"] == 2)
de3 = check("project3 exam", call("POST", pp3 + "/dev-exams", T["developer"], {"title": "시험", "timeLimitMin": 10, "passScore": 50, "maxAttempts": 1, "required": True, "sortOrder": 1}), 201)
check("dev questions import commit", call("POST", pp3 + f"/dev-exams/{de3.get('devExamId')}/dev-exam-questions/import", T["developer"], multipart={
    "mode": "commit", "file": csv_file("q.csv", "type,question,choices,answer,points,sortOrder\nMULTIPLE,2+2?,3|4|5,2,10,1\nSHORT,수도?,,서울,10,2\nESSAY,쓰라,,,10,3\n")}),
      200, lambda b: b["createdCount"] == 3)
check("project3 curriculum", call("GET", pp3 + "/curriculum", T["developer"]), 200,
      lambda b: len(b["lessons"]) == 2 and len(b["exams"][0]["questions"]) == 3 and b["exams"][0]["questions"][0]["choices"] == ["3", "4", "5"])
check("project3 status", call("GET", pp3, T["developer"]), 200, lambda b: b["status"] == "DEVELOPING" and b["totalDurationSec"] == 150)

section("자동 채점, 응시 제한, 기간 검사")
g1 = check("class2 re-apply", call("POST", f"/classes/{cid2}/enrollments", T["learner2"]), 201, lambda b: b["status"] == "APPLIED")
g = g1.get("enrollmentId")
check("class2 re-approve", call("POST", f"/enrollments/{g}/approve", T["operator2"]), 200)
check("my enrollments keeps history", call("GET", "/enrollments?sort=appliedAt,desc", T["learner2"]), 200,
      lambda b: b["totalElements"] == 3 and b["items"][0]["status"] == "ENROLLED")
l2 = check("class2 lessons", call("GET", f"/classes/{cid2}/lessons", T["learner2"]), 200, lambda b: len(b) == 2)
check("canceled enrollment NOT_ENROLLED", call("PUT", f"/enrollments/{f1.get('enrollmentId')}/lesson-progresses/{(l2 or [{}])[0].get('id')}", T["learner2"],
                                              {"positionSec": 0, "playbackRate": 1.0}), 400, code("ENROLLMENT_NOT_ENROLLED"))
check("lesson of other class 404", call("PUT", f"/enrollments/{g}/lesson-progresses/{lessons[0]['id']}", T["learner2"], {"positionSec": 0, "playbackRate": 1.0}), 404)
ae = check("auto exam create", call("POST", f"/classes/{cid2}/exams", T["operator2"],
                                    {"title": "자동 채점 시험", "timeLimitMin": 10, "passScore": 60, "maxAttempts": 1, "required": False, "openAt": iso(now - day), "closeAt": iso(now + day)}), 201)
aq = f"/exams/{ae.get('examId')}/exam-questions"
check("auto q1", call("POST", aq, T["operator2"], {"type": "MULTIPLE", "question": "2+2?", "choices": ["3", "4"], "answer": "2", "points": 30, "sortOrder": 1}), 201)
check("auto q2", call("POST", aq, T["operator2"], {"type": "SHORT", "question": "수도?", "choices": None, "answer": "서울", "points": 70, "sortOrder": 2}), 201)
fe = check("future exam create", call("POST", f"/classes/{cid2}/exams", T["operator2"],
                                    {"title": "미래 시험", "timeLimitMin": 10, "passScore": 60, "maxAttempts": 1, "required": False, "openAt": iso(now + day), "closeAt": iso(now + 2 * day)}), 201)
check("exam not open", call("POST", f"/exams/{fe.get('examId')}/exam-attempts", T["learner2"], {"enrollmentId": g}), 400, code("EXAM_NOT_OPEN"))
check("exam not open en", call("POST", f"/exams/{fe.get('examId')}/exam-attempts", T["learner2"], {"enrollmentId": g}, headers={"Accept-Language": "en"}), 400,
      lambda b: b["code"] == "EXAM_NOT_OPEN" and b["message"] == "The exam is not open.")
# 응시할 시험이 수강 건의 차수에 속하지 않으면 접근 범위 밖이라 404이고, 속하지만 수강 중이 아니면 400이다
check("attempt with other class enrollment 404", call("POST", f"/exams/{ae.get('examId')}/exam-attempts", T["learner1"], {"enrollmentId": eid}), 404,
      lambda b: b["details"] == {"examId": ae["examId"]})
check("attempt with completed enrollment", call("POST", f"/exams/{xid}/exam-attempts", T["learner1"], {"enrollmentId": eid}), 400, code("ENROLLMENT_NOT_ENROLLED"))
aat = check("auto attempt", call("POST", f"/exams/{ae.get('examId')}/exam-attempts", T["learner2"], {"enrollmentId": g}), 201, lambda b: len(b["questions"]) == 2)
aqs = (aat.get("questions") or [{}, {}])
check("auto answer 1 wrong", call("PUT", f"/exam-attempts/{aat.get('id')}/exam-answers/{aqs[0].get('id')}", T["learner2"], {"answerText": "1"}), 204)
check("auto answer 2 right", call("PUT", f"/exam-attempts/{aat.get('id')}/exam-answers/{aqs[1].get('id')}", T["learner2"], {"answerText": " 서울 "}), 204)
check("auto submit graded", call("POST", f"/exam-attempts/{aat.get('id')}/submit", T["learner2"]), 200,
      lambda b: b["status"] == "GRADED" and b["score"] == 70 and b["passed"] is True)
check("auto result", call("GET", f"/exam-attempts/{aat.get('id')}/result", T["learner2"]), 200,
      lambda b: [x["correct"] for x in b["answers"]] == [False, True] and [x["score"] for x in b["answers"]] == [0, 70])
check("attempt limit", call("POST", f"/exams/{ae.get('examId')}/exam-attempts", T["learner2"], {"enrollmentId": g}), 400, code("EXAM_ATTEMPT_LIMIT_EXCEEDED"))
check("class2 exams my attempt", call("GET", f"/classes/{cid2}/exams", T["learner2"]), 200,
      lambda b: len(b) == 3 and [x for x in b if x["id"] == ae["examId"]][0]["myAttempt"]["canAttempt"] is False)
cs = check("closed survey create", call("POST", f"/classes/{cid2}/surveys", T["operator2"],
                                      dict(sbody, title="지난 설문", openAt=iso(now - 3 * day), closeAt=iso(now - 2 * day), questions=svq[:1])), 201)
csq = check("closed survey questions", call("GET", f"/surveys/{cs.get('surveyId')}/survey-questions", T["learner2"]), 200, lambda b: len(b) == 1)
check("survey not open", call("POST", f"/surveys/{cs.get('surveyId')}/survey-responses", T["learner2"],
                              {"enrollmentId": g, "answers": [{"surveyQuestionId": (csq or [{}])[0].get("id"), "ratingValue": 3, "textValue": None}]}), 400, code("SURVEY_NOT_OPEN"))
os1 = check("open survey create", call("POST", f"/classes/{cid2}/surveys", T["operator2"], dict(sbody, title="선택 설문", questions=svq[:1])), 201)
osq = check("open survey questions", call("GET", f"/surveys/{os1.get('surveyId')}/survey-questions", T["learner2"]), 200)
osb = {"enrollmentId": g, "answers": [{"surveyQuestionId": (osq or [{}])[0].get("id"), "ratingValue": 3, "textValue": None}]}
check("open survey respond", call("POST", f"/surveys/{os1.get('surveyId')}/survey-responses", T["learner2"], osb), 201)
check("open survey respond again", call("POST", f"/surveys/{os1.get('surveyId')}/survey-responses", T["learner2"], osb), 400, code("SURVEY_ALREADY_SUBMITTED"))
check("class2 not completed", call("GET", f"/enrollments/{g}", T["learner2"]), 200, lambda b: b["status"] == "ENROLLED" and b["examTotal"] == 1 and b["examPassed"] == 0)

section("시험 만료")
# 만료된 뒤의 답안 저장은 오류를 반환하고, 제출은 만료 시점까지 저장된 답안으로 채점한다(7.3)
def start_exam(title, exam_id, operator, learner, enrollment_id, close):
    """시험에 응시를 시작해 정답을 저장하고 (응시 ID, 문항 ID)를 반환한다."""
    att = check(f"{title} attempt", call("POST", f"/exams/{exam_id}/exam-attempts", learner, {"enrollmentId": enrollment_id}), 201,
                lambda b: instant(b["expiresAt"]) <= close)
    qid = (att.get("questions") or [{}])[0].get("id")
    check(f"{title} answer", call("PUT", f"/exam-attempts/{att.get('id')}/exam-answers/{qid}", learner, {"answerText": "2"}), 204)
    return att.get("id"), qid


def wait_until(when, extra=1.5):
    time.sleep(max(0.0, (when - datetime.datetime.now(KST)).total_seconds()) + extra)


def wait_status(path, token, status, seconds):
    """대상의 status가 지정한 상태로 변경될 때까지 기다리고 마지막 응답을 반환한다."""
    limit = time.monotonic() + seconds
    while True:
        got = call("GET", path, token)
        if got[0] != 200 or got[1].get("status") == status or time.monotonic() > limit:
            return got
        time.sleep(1)


if BATCH:
    # 필수 시험 하나만 수료 조건인 차수를 준비한다. 제출하지 않은 응시를 배치가 제출하면 합격해 수료한다.
    # 배치가 실행된 직후에 아래의 만료 시험을 시작하므로, 그 응시를 배치가 먼저 제출하는 일이 없다.
    bc = check("batch class create", call("POST", "/classes", T["manager"], dict(cbody, courseId=m2.get("id"), cohortName="배치", title="배치 확인 차수", minProgressRate=0)), 201)
    bid = bc.get("id")
    bs = call("GET", f"/classes/{bid}/surveys", T["survey"])[1]
    check("batch class survey delete", call("DELETE", f"/surveys/{bs[0]['id']}", T["operator"]), 204)
    ba = call("GET", f"/classes/{bid}/assignments", T["operator"])[1]
    check("batch class assignment delete", call("DELETE", f"/assignments/{ba[0]['id']}", T["operator"]), 204)
    bx = call("GET", f"/classes/{bid}/exams", T["operator"])[1][0]
    bq = check("batch class questions", call("GET", f"/exams/{bx['id']}/exam-questions", T["operator"]), 200, lambda b: [q["type"] for q in b] == ["MULTIPLE", "ESSAY"])
    check("batch class essay delete", call("DELETE", f"/exams/{bx['id']}/exam-questions/{bq[1]['id']}", T["operator"]), 204)
    check("batch class open", call("POST", f"/classes/{bid}/open", T["operator"]), 200)
    be = check("batch class apply", call("POST", f"/classes/{bid}/enrollments", T["learner2"]), 201).get("enrollmentId")
    check("batch class approve", call("POST", f"/enrollments/{be}/approve", T["operator"]), 200)
    bclose = datetime.datetime.now(KST).replace(microsecond=0) + datetime.timedelta(seconds=6)
    check("batch exam close soon", call("PUT", f"/exams/{bx['id']}", T["operator"], {
        "title": "배치 만료 시험", "timeLimitMin": 30, "passScore": 60, "maxAttempts": 2, "required": True, "openAt": iso(now - day), "closeAt": iso(bclose)}), 200)
    x2, _ = start_exam("batch exam", bx["id"], T["operator"], T["learner2"], be, bclose)
    check("batch class not completed yet", call("GET", f"/enrollments/{be}", T["learner2"]), 200, lambda b: b["status"] == "ENROLLED")
    check("expired attempt submitted by batch", wait_status(f"/exam-attempts/{x2}", T["learner2"], "GRADED", 90), 200,
          lambda b: b["status"] == "GRADED" and b["score"] == 100 and b["passed"] is True and instant(b["submittedAt"]) == bclose)
    check("completed by batch", call("GET", f"/enrollments/{be}", T["learner2"]), 200,
          lambda b: b["status"] == "COMPLETED" and b["completed"] is True and b["examPassed"] == 1)
else:
    skipped.append("시험 만료 배치(LMS_SMOKE_BATCH=1일 때 확인한다)")

close1 = datetime.datetime.now(KST).replace(microsecond=0) + datetime.timedelta(seconds=6)
ex1 = check("expiry exam create", call("POST", f"/classes/{cid2}/exams", T["operator2"],
                                     {"title": "만료 시험", "timeLimitMin": 5, "passScore": 60, "maxAttempts": 1, "required": False, "openAt": iso(now - day), "closeAt": iso(close1)}), 201)
check("expiry exam question", call("POST", f"/exams/{ex1.get('examId')}/exam-questions", T["operator2"],
                                 {"type": "MULTIPLE", "question": "2+2?", "choices": ["3", "4"], "answer": "2", "points": 10, "sortOrder": 1}), 201)
la = check("short assignment create", call("POST", f"/classes/{cid2}/assignments", T["operator2"],
                                         {"title": "곧 마감되는 과제", "description": "설명", "dueAt": iso(close1), "maxScore": 10, "required": False}), 201)
x1, xq1 = start_exam("expiry exam", ex1.get("examId"), T["operator2"], T["learner2"], g, close1)
wait_until(close1)
check("answer after expiry", call("PUT", f"/exam-attempts/{x1}/exam-answers/{xq1}", T["learner2"], {"answerText": "1"}), 400, code("EXAM_ATTEMPT_EXPIRED"))
check("submit after expiry", call("POST", f"/exam-attempts/{x1}/submit", T["learner2"]), 200,
      lambda b: b["status"] == "GRADED" and b["score"] == 100 and b["passed"] is True)
check("start after close", call("POST", f"/exams/{ex1.get('examId')}/exam-attempts", T["learner2"], {"enrollmentId": g}), 400, code("EXAM_NOT_OPEN"))
check("assignment submit after due", call("POST", f"/assignments/{la.get('assignmentId')}/submissions", T["learner2"], multipart={"enrollmentId": g, "content": "늦은 제출"}),
      400, code("ASSIGNMENT_DUE_DATE_PASSED"))

section("대기열 승급과 순번 당기기")
T["imp1"] = login("imp1@example.com", NEW_PW)
T["imp2"] = login("imp2@example.com", NEW_PW)
w1 = check("waiting 1", call("POST", f"/classes/{cid2}/enrollments", T["learner1"]), 201, lambda b: b["status"] == "WAITING" and b["waitingNo"] == 1)
w2 = check("waiting 2", call("POST", f"/classes/{cid2}/enrollments", T["imp1"]), 201, lambda b: b["status"] == "WAITING" and b["waitingNo"] == 2)
w3 = check("waiting 3", call("POST", f"/classes/{cid2}/enrollments", T["imp2"]), 201, lambda b: b["status"] == "WAITING" and b["waitingNo"] == 3)
check("waiting counts", call("GET", f"/classes/{cid2}", T["operator2"]), 200, lambda b: b["enrolledCount"] == 1 and b["waitingCount"] == 3)
check("waiting cancel first", call("DELETE", f"/enrollments/{w1.get('enrollmentId')}", T["learner1"]), 204)
check("waiting list shifted", call("GET", f"/classes/{cid2}/enrollments?status=WAITING&sort=waitingNo,asc", T["operator2"]), 200,
      lambda b: [(x["email"], x["waitingNo"]) for x in b["items"]] == [("imp1@example.com", 1), ("imp2@example.com", 2)])
check("force-cancel enrolled", call("POST", f"/enrollments/{g}/force-cancel", T["operator2"], {"reason": "운영 사유"}), 200, lambda b: b["status"] == "CANCELED")
check("first waiter promoted", call("GET", f"/enrollments/{w2.get('enrollmentId')}", T["imp1"]), 200, lambda b: b["status"] == "APPLIED" and b["waitingNo"] is None)
check("second waiter shifted", call("GET", f"/enrollments/{w3.get('enrollmentId')}", T["imp2"]), 200, lambda b: b["status"] == "WAITING" and b["waitingNo"] == 1)
check("counts after promotion", call("GET", f"/classes/{cid2}", T["operator2"]), 200, lambda b: b["enrolledCount"] == 1 and b["waitingCount"] == 1)
check("learning record kept after force-cancel", call("GET", f"/exam-attempts/{x1}/result", T["learner2"]), 200, lambda b: b["score"] == 100)

section("수료 판정")
# 네 조건 가운데 셋을 충족한 상태에서 마지막 조건을 충족하는 요청의 직후에 수료하는지 확인한다(7.1).
# 설문이 마지막인 경우는 설문 구간에서, 배치의 자동 제출이 마지막인 경우는 시험 만료 구간에서 확인한다
jc = check("judge class create", call("POST", "/classes", T["manager"], dict(cbody, courseId=m2.get("id"), cohortName="수료", title="수료 확인 차수", capacity=10, minProgressRate=100)), 201)
jid = jc.get("id")
check("judge class open", call("POST", f"/classes/{jid}/open", T["operator"]), 200)
WHO = ["learner2", "learner1", "imp1", "imp2"]
E = {}
for w in WHO:
    E[w] = check(f"judge apply {w}", call("POST", f"/classes/{jid}/enrollments", T[w]), 201, lambda b: b["status"] == "APPLIED").get("enrollmentId")
    check(f"judge approve {w}", call("POST", f"/enrollments/{E[w]}/approve", T["operator"]), 200)
jl = check("judge lessons", call("GET", f"/classes/{jid}/lessons", T["learner1"]), 200, lambda b: len(b) == 2)
ja = check("judge assignments", call("GET", f"/classes/{jid}/assignments", T["learner1"]), 200, lambda b: [x["required"] for x in b] == [True])[0]["id"]
jx = check("judge exams", call("GET", f"/classes/{jid}/exams", T["learner1"]), 200, lambda b: [x["required"] for x in b] == [True])[0]["id"]
js = check("judge surveys", call("GET", f"/classes/{jid}/surveys", T["learner1"]), 200, lambda b: [x["required"] for x in b] == [True])[0]["id"]
jq = check("judge survey questions", call("GET", f"/surveys/{js}/survey-questions", T["learner1"]), 200, lambda b: len(b) == 3)


def judge_state(name, w, status):
    check(f"{name} -> {status}", call("GET", f"/enrollments/{E[w]}", T[w]), 200,
          lambda b: b["status"] == status and b["completed"] is (status == "COMPLETED"))


def judge_progress(w, lesson, position):
    return check(f"judge progress {w}", call("PUT", f"/enrollments/{E[w]}/lesson-progresses/{lesson['id']}", T[w], {"positionSec": position, "playbackRate": 2.0}), 200,
                 lambda b: b["completed"] is (position > 0))


def judge_submit(w):
    return check(f"judge assignment submit {w}", call("POST", f"/assignments/{ja}/submissions", T[w], multipart={"enrollmentId": E[w], "content": "내용", "file": ("보고서.pdf", b"%PDF-1.4")}), 201).get("submissionId")


def judge_exam(w):
    """응시해 객관식의 정답과 서술형 답안을 제출하고 채점할 서술형 답안의 ID를 반환한다."""
    a = check(f"judge exam start {w}", call("POST", f"/exams/{jx}/exam-attempts", T[w], {"enrollmentId": E[w]}), 201)
    for question, answer in zip(a.get("questions", []), ["2", "서술 답"]):
        check(f"judge exam answer {w}", call("PUT", f"/exam-attempts/{a['id']}/exam-answers/{question['id']}", T[w], {"answerText": answer}), 204)
    check(f"judge exam submit {w}", call("POST", f"/exam-attempts/{a.get('id')}/submit", T[w]), 200, lambda b: b["status"] == "SUBMITTED" and b["passed"] is None)
    waiting = check(f"judge essay waiting {w}", call("GET", f"/exams/{jx}/exam-answers?graded=false", T["instructor"]), 200)
    return [x["examAnswerId"] for x in waiting.get("items", []) if x["examAttemptId"] == a.get("id")][0]


def judge_grade(w, answer_id):
    check(f"judge essay grade {w}", call("POST", f"/exam-answers/{answer_id}/grade", T["instructor"], {"score": 50, "feedback": None}), 200,
          lambda b: b["attemptStatus"] == "GRADED" and b["attemptScore"] == 100)


def judge_survey(w):
    check(f"judge survey {w}", call("POST", f"/surveys/{js}/survey-responses", T[w], {"enrollmentId": E[w], "answers": [
        {"surveyQuestionId": jq[0]["id"], "ratingValue": 4}, {"surveyQuestionId": jq[1]["id"], "textValue": "예"},
        {"surveyQuestionId": jq[2]["id"], "textValue": "의견"}]}), 201)


essay = {}
for w in WHO:
    judge_survey(w)
    essay[w] = judge_exam(w)
    if w != "imp1":
        judge_grade(w, essay[w])
    if w != "learner1":
        sub_id = judge_submit(w)
check("judge reject imp2", call("POST", f"/assignments/{ja}/submissions/{sub_id}/grade", T["instructor"], {"score": 0, "feedback": "다시", "status": "REJECTED"}), 200)
for w in WHO:
    for l in jl:
        judge_progress(w, l, 0)
time.sleep(5.3)
for w in WHO:
    judge_progress(w, jl[0], 10)
    if w != "learner2":
        judge_progress(w, jl[1], 10)
for w in WHO:
    judge_state(f"judge before last {w}", w, "ENROLLED")
judge_progress("learner2", jl[1], 10)
judge_state("last is progress", "learner2", "COMPLETED")
judge_submit("learner1")
judge_state("last is assignment", "learner1", "COMPLETED")
judge_grade("imp1", essay["imp1"])
judge_state("last is essay grading", "imp1", "COMPLETED")
check("judge resubmit imp2", call("PUT", f"/assignments/{ja}/submissions/{sub_id}", T["imp2"], multipart={"content": "다시 제출"}), 200, lambda b: b["versionNo"] == 2)
judge_state("last is resubmission", "imp2", "COMPLETED")
check("progress after completion", call("PUT", f"/enrollments/{E['learner2']}/lesson-progresses/{jl[0]['id']}", T["learner2"], {"positionSec": 0, "playbackRate": 1.0}), 400,
      code("ENROLLMENT_NOT_ENROLLED"))
check("judge completed list", call("GET", f"/classes/{jid}/enrollments?completed=true", T["instructor"]), 200, lambda b: b["totalElements"] == 4)

section("수강 기간 만료")
# 학습 종료일은 신청 종료 일시보다 앞설 수 없어, 개설할 때 이미 지난 차수는 API로 준비할 수 없다.
# 서버의 기본 시간대(한국)보다 날짜가 하루 늦은 시간대로 개설하면 한국의 날짜로는 종료일이 지난 차수가 된다
WEST = {"X-Time-Zone": "Etc/GMT+12"}
west_now = datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=-12)))
west_end = (west_now + day).replace(hour=0, minute=0, second=0, microsecond=0)
if not BATCH:
    skipped.append("수강 기간 만료 배치(LMS_SMOKE_BATCH=1일 때 확인한다)")
elif west_now.date() >= datetime.datetime.now(KST).date() or west_end - west_now < datetime.timedelta(minutes=10):
    skipped.append("수강 기간 만료 배치(한국 시각 0시부터 20시 50분까지만 확인할 수 있다)")
else:
    vb = dict(cbody, courseId=m2.get("id"), cohortName="만료", title="만료 확인 차수", capacity=2, startDate=str(west_now.date()), endDate=str(west_now.date()),
              applyEndAt=iso(west_now + datetime.timedelta(minutes=5)))
    check("ended class create in default zone", call("POST", "/classes", T["manager"], vb), 400, code("COMMON_VALIDATION_FAILED"))
    vc = check("ended class create", call("POST", "/classes", T["manager"], vb, headers=WEST), 201)
    vid = vc.get("id")
    check("ended class open", call("POST", f"/classes/{vid}/open", T["operator"]), 200)
    v1 = check("ended class apply 1", call("POST", f"/classes/{vid}/enrollments", T["learner1"]), 201).get("enrollmentId")
    v2 = check("ended class apply 2", call("POST", f"/classes/{vid}/enrollments", T["learner2"]), 201).get("enrollmentId")
    check("ended class approve 1", call("POST", f"/enrollments/{v1}/approve", T["operator"]), 200)
    check("expired by batch", wait_status(f"/enrollments/{v1}", T["learner1"], "EXPIRED", 30), 200, lambda b: b["status"] == "EXPIRED" and b["completed"] is False)
    check("applied is not expired", call("GET", f"/enrollments/{v2}", T["learner2"]), 200, lambda b: b["status"] == "APPLIED")
    vl = call("GET", f"/classes/{vid}/lessons", T["operator"])[1]
    check("progress after expiry", call("PUT", f"/enrollments/{v1}/lesson-progresses/{vl[0]['id']}", T["learner1"], {"positionSec": 0, "playbackRate": 1.0}), 400,
          code("ENROLLMENT_NOT_ENROLLED"))
    check("completed is not expired", call("GET", f"/enrollments/{E['learner1']}", T["learner1"]), 200, lambda b: b["status"] == "COMPLETED")

section("언어와 시간대")
EN = {"Accept-Language": "en"}
arch = f"/notices/{n1.get('id')}/publish"
check("message ko default", call("POST", arch, T["notice"]), 400, lambda b: b["message"] == "작성 중인 공지만 게시하거나 삭제할 수 있습니다. (현재 상태: ARCHIVED)")
check("message en", call("POST", arch, T["notice"], headers=EN), 400,
      lambda b: b["message"] == "Only a draft notice can be published or deleted. (current status: ARCHIVED)" and b["code"] == "NOTICE_NOT_DRAFT")
check("message browser en", call("POST", arch, T["notice"], headers={"Accept-Language": "en-US,en;q=0.9,ko;q=0.8"}), 400, lambda b: b["message"].startswith("Only a draft"))
check("message unsupported language is ko", call("POST", arch, T["notice"], headers={"Accept-Language": "fr"}), 400, lambda b: b["message"].startswith("작성 중인 공지만"))
check("reason ko", call("GET", "/notices?size=500", T["notice"]), 400,
      lambda b: b["errors"] == [{"field": "size", "value": 500, "code": "COMMON_MAX", "reason": "100 이하여야 합니다."}] and b["message"] == "요청값이 올바르지 않습니다.")
check("reason en", call("GET", "/notices?size=500", T["notice"], headers=EN), 400,
      lambda b: b["errors"] == [{"field": "size", "value": 500, "code": "COMMON_MAX", "reason": "Must be 100 or less."}] and b["message"] == "The request is invalid.")
check("401 en", call("GET", "/classes", headers=EN), 401, lambda b: b["message"] == "Authentication is required.")
check("403 en", call("GET", "/users", T["learner1"], headers=EN), 403, lambda b: b["message"] == "You do not have permission." and b["details"]["permission"] == "user:read")
check("404 en", call("GET", f"/classes/{uuid.uuid4()}", T["manager"], headers=EN), 404, lambda b: b["message"] == "The resource was not found.")
check("enrollment message en", call("POST", f"/classes/{cid}/enrollments", T["learner2"], headers=EN), 400, lambda b: b["message"] == "The class is not open for enrollment.")
check("import reason en", call("POST", "/users/import", T["admin"], headers=EN, multipart={
    "file": csv_file("u.csv", f"email,name,initialPassword\nlearner1@example.com,중복,{NEW_PW}\n")}), 200, lambda b: b["errors"][0]["reason"] == "The value is already in use or duplicated.")

BAD_ZONE = {"X-Time-Zone": "Asia/Nowhere"}
rng = f"/notices?from={today}&to={today}"
check("bad time zone", call("GET", rng, T["notice"], headers=BAD_ZONE), 400,
      lambda b: reason("X-Time-Zone", "COMMON_TYPE_MISMATCH")(b) and b["errors"][0]["value"] == "Asia/Nowhere")
check("bad time zone on class create", call("POST", "/classes", T["manager"], dict(cbody, courseId=m2.get("id")), headers=BAD_ZONE), 400, reason("X-Time-Zone", "COMMON_TYPE_MISMATCH"))
check("bad time zone ignored where unused", call("GET", "/roles", T["admin"], headers=BAD_ZONE), 200)
# 게시 시작일의 날짜는 요청의 시간대로 정한다. 같은 공지라도 시간대가 다르면 다른 날짜로 조회된다
started = instant(nb["startAt"])
for zone, hours in (("Asia/Seoul", 9), ("Etc/GMT+12", -12), ("Pacific/Kiritimati", 14)):
    d = started.astimezone(datetime.timezone(datetime.timedelta(hours=hours))).date()
    check(f"notice period in {zone}", call("GET", f"/notices?from={d}&to={d}&keyword=공지", T["notice"], headers={"X-Time-Zone": zone}), 200, lambda b: b["totalElements"] == 2)
    check(f"notice period next day in {zone}", call("GET", f"/notices?from={d + day}&to={d + day}&keyword=공지", T["notice"], headers={"X-Time-Zone": zone}), 200, lambda b: b["totalElements"] == 0)
check("datetime without offset", call("POST", "/notices", T["notice"], dict(nb, startAt="2026-12-13T15:00:00")), 400, code("COMMON_VALIDATION_FAILED"))
check("datetime response is UTC", call("POST", "/notices", T["notice"], dict(nb, title="시각 확인", startAt="2026-12-13T15:00:00+09:00")), 201, lambda b: b["startAt"] == "2026-12-13T06:00:00Z")

section("API 문서")
with urllib.request.urlopen(BASE.removesuffix("/api/v1") + "/v3/api-docs") as res:
    docs = json.load(res)
# 정의서의 API 123개와 로그인이다
operations = sum(m in ("get", "post", "put", "delete") for p in docs["paths"].values() for m in p)
check("api docs operations", (res.status, {"operations": operations}), 200, lambda b: b["operations"] == 124)
without_success = [f"{m.upper()} {path}" for path, p in docs["paths"].items() for m in p
                   if m in ("get", "post", "put", "delete") and not any(c.startswith("2") for c in p[m]["responses"])]
check("api docs success responses", (res.status, {"without_success": without_success}), 200,
      lambda b: b["without_success"] == [])

print()
print("구간별 결과(통과/확인)")
for name, count, failed in sections:
    print(f"  {name}: {count - failed}/{count}")
total = sum(x[1] for x in sections)
print(f"TOTAL: {total}  PASS: {total - len(fails)}  FAIL: {len(fails)}")
print("FAILED:", fails if fails else "none")
print("SKIPPED:", skipped if skipped else "none")
sys.exit(1 if fails else 0)
