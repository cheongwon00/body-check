// 목(mock) 사진 30장을 올리고 평가를 넣는다. 서버가 켜져 있어야 한다.
//
//   node mock/seed.mjs                          → http://localhost:8080 에 넣는다
//   node mock/seed.mjs https://내도메인          → 다른 서버에 넣는다
//   MOCK_PASSWORD=비밀번호 node mock/seed.mjs    → 목 사진의 비밀번호를 정한다 (기본값 mock1234)
//
// 여러 번 실행해도 된다. 이미 올라간 닉네임은 건너뛰고, 이미 준 평가는 다시 들어가지 않는다.
// 지울 때는 node mock/remove.mjs 를 쓴다.
import { readFile } from 'node:fs/promises'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const BASE_URL = (process.argv[2] ?? 'http://localhost:8080').replace(/\/$/, '')
const PASSWORD = process.env.MOCK_PASSWORD ?? 'mock1234'
const HERE = dirname(fileURLToPath(import.meta.url))

/** 목 사진의 닉네임. remove.mjs 도 이 목록을 쓴다. */
export const NICKNAMES = [
  '쇠질중독', '어깨깡패', '하체장인', '새벽러너', '벌크업중', '등근육맛집', '삼대오백', '프레스왕', '스쿼트러버', '턱걸이장인',
  '복근공사중', '헬창지망생', '데드리프터', '오운완', '닭가슴살', '풀업머신', '체지방사냥', '근손실방지', '득근득근', '헬린이3개월',
  '필라테스퀸', '힙업장인', '러닝크루', '바디프로필', '홈트요정', '요가하는곰', '클라이밍러', '수영하는날', '단백질쉐이크', '오늘도운동',
]

// 실행할 때마다 같은 결과가 나오도록, 정해진 씨앗으로 난수를 만든다.
function createRandom(seed) {
  let state = seed
  return () => {
    state = (state * 1664525 + 1013904223) % 4294967296
    return state / 4294967296
  }
}
const random = createRandom(20261204)

/** 평가자 40명. 실제 사용자의 브라우저 식별값 자리에 넣는 가짜 값이다. */
const RATERS = Array.from({ length: 40 }, (_, i) => `00000000-0000-4000-8000-${String(i + 1).padStart(12, '0')}`)

/** 사진마다 평가 수와 목표 평균을 정한다. 평가 없음, 5개 미만(순위 없음), 많은 것을 섞는다. */
function planFor(index) {
  if (index % 10 === 9) return { count: 0, mean: 0 }
  if (index % 10 === 8) return { count: 1 + Math.floor(random() * 4), mean: 2.5 + random() * 2 }
  return { count: 5 + Math.floor(random() * 36), mean: 2.2 + random() * 2.6 }
}

/** 평균이 mean 근처가 되도록 1~5점 하나를 뽑는다. */
function pickScore(mean) {
  const value = mean + (random() + random() + random() - 1.5) * 1.6
  return Math.max(1, Math.min(5, Math.round(value)))
}

async function api(path, init = {}) {
  const response = await fetch(BASE_URL + path, init)
  const text = await response.text()
  let body = null
  try {
    body = text ? JSON.parse(text) : null
  } catch {
    // JSON 이 아닌 응답
  }
  return { status: response.status, body }
}

async function upload(nickname, fileName) {
  const form = new FormData()
  form.append('image', new Blob([await readFile(join(HERE, 'images', fileName))], { type: 'image/jpeg' }), fileName)
  form.append('nickname', nickname)
  form.append('password', PASSWORD)
  const created = await api('/api/images', { method: 'POST', body: form })
  if (created.status === 201) return { id: created.body.id, isNew: true }
  if (created.body?.code === 'NICKNAME_DUPLICATED') {
    // 이미 올라가 있으면 번호만 찾아 온다. 삭제된 닉네임이면 찾을 수 없어서 건너뛴다.
    const found = await api(`/api/images/nickname/${encodeURIComponent(nickname)}`)
    return found.status === 200 ? { id: found.body.id, isNew: false } : null
  }
  throw new Error(`${nickname} 업로드 실패: ${created.status} ${JSON.stringify(created.body)}`)
}

async function rate(imageId, raterKey, score) {
  const result = await api(`/api/images/${imageId}/ratings`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Rater-Key': raterKey },
    body: JSON.stringify({ score }),
  })
  if (result.status === 201) return true
  if (result.body?.code === 'ALREADY_RATED') return false
  throw new Error(`평가 실패 (사진 ${imageId}): ${result.status} ${JSON.stringify(result.body)}`)
}

async function main() {
  console.log(`대상 서버: ${BASE_URL}`)
  let uploaded = 0
  let skipped = 0
  let ratings = 0

  for (let index = 0; index < NICKNAMES.length; index++) {
    const nickname = NICKNAMES[index]
    const plan = planFor(index)
    // 평가자를 섞어서 앞에서부터 plan.count 명이 평가한다.
    const raters = [...RATERS].sort(() => random() - 0.5).slice(0, plan.count)
    const scores = raters.map(() => pickScore(plan.mean))

    const image = await upload(nickname, `mock-${String(index + 1).padStart(2, '0')}.jpg`)
    if (!image) {
      skipped++
      console.log(`- ${nickname}: 건너뜀 (삭제된 닉네임)`)
      continue
    }
    if (image.isNew) uploaded++
    else skipped++

    let added = 0
    for (let i = 0; i < raters.length; i++) {
      if (await rate(image.id, raters[i], scores[i])) added++
    }
    ratings += added
    console.log(`- ${nickname}: ${image.isNew ? '올림' : '이미 있음'}, 평가 ${added}개 추가`)
  }

  console.log(`\n끝. 새로 올린 사진 ${uploaded}장, 건너뛴 사진 ${skipped}장, 넣은 평가 ${ratings}개`)
}

// 이 파일을 직접 실행했을 때만 넣는다 (remove.mjs 가 닉네임 목록만 가져다 쓸 때는 실행하지 않는다).
if (process.argv[1] === fileURLToPath(import.meta.url)) {
  main().catch((error) => {
    console.error(error.message === 'fetch failed' ? `서버에 연결할 수 없습니다: ${BASE_URL} (서버가 켜져 있나요?)` : error.message)
    process.exit(1)
  })
}
