// seed.mjs 로 넣은 목(mock) 사진을 지운다. 실제 사용자가 모이면 실행한다.
//
//   node mock/remove.mjs                          → http://localhost:8080 에서 지운다
//   node mock/remove.mjs https://내도메인          → 다른 서버에서 지운다
//   MOCK_PASSWORD=비밀번호 node mock/remove.mjs    → seed 때 정한 비밀번호 (기본값 mock1234)
//
// 사용자가 자기 사진을 지울 때와 같은 API 를 쓴다: 사진 파일은 지워지고, 목록과 랭킹에서 빠진다.
// 지운 닉네임은 다시 쓸 수 없다 (서비스의 규칙).
import { NICKNAMES } from './seed.mjs'

const BASE_URL = (process.argv[2] ?? 'http://localhost:8080').replace(/\/$/, '')
const PASSWORD = process.env.MOCK_PASSWORD ?? 'mock1234'

let removed = 0
let missing = 0
try {
  console.log(`대상 서버: ${BASE_URL}`)
  for (const nickname of NICKNAMES) {
    const response = await fetch(`${BASE_URL}/api/images/delete`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ nickname, password: PASSWORD }),
    })
    if (response.status === 204) {
      removed++
      console.log(`- ${nickname}: 지움`)
    } else if (response.status === 404) {
      missing++
    } else {
      const body = await response.json().catch(() => null)
      // 비밀번호가 다르면 실제 사용자가 같은 닉네임으로 올린 사진일 수 있으니 건드리지 않는다.
      console.log(`- ${nickname}: 지우지 않음 (${body?.code ?? response.status})`)
    }
  }
  console.log(`\n끝. 지운 사진 ${removed}장, 이미 없던 사진 ${missing}장`)
} catch (error) {
  console.error(error.message === 'fetch failed' ? `서버에 연결할 수 없습니다: ${BASE_URL} (서버가 켜져 있나요?)` : error.message)
  process.exit(1)
}
