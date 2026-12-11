---
name: no-personal-info-in-repo
description: "CoffeeBench 저장소는 공개 예정이라 문서 링크·이메일·실명을 파일과 커밋에 넣지 않고, 진행 문서 링크는 사용자가 세션 시작 때 직접 준다"
metadata:
  node_type: memory
  type: feedback
  originSessionId: a8bea7ac-9881-4a3e-a342-41331299fabe
  modified: 2026-12-11T00:55:15.393Z
---

저장소(파일과 커밋 메타데이터 모두)에 개인정보를 넣지 않는다: 진행 문서(Google 문서) 링크, 이메일, 실명 등. 진행 문서 링크는 사용자가 세션을 시작할 때 수동으로 알려 주며, 알려 주지 않았으면 작업 전에 먼저 요청한다.

**Why:** 사용자가 다른 컴퓨터에서 이어 작업하려고 저장소를 공개 GitHub 저장소로 올리기로 함(2026-12-11). "링크 등 정보는 전부 숨기고 다음 세션에서 수동으로 공급"하겠다고 지시.
**How to apply:** 커밋 작성자 이메일은 GitHub noreply 주소를 쓴다. CLAUDE.md·docs·코드에 URL이나 계정 정보를 쓰지 않는다. 관련: [[decision-workflow]]
