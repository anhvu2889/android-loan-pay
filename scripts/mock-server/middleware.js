/**
 * LoanPay mock-server middleware — the endpoints json-server's collection
 * model can't express. Run via:
 *
 *   npx json-server@0.17.4 db.json --port 3000 --middlewares middleware.js
 *
 * POST /token  (grant_type=refresh_token)
 *   Issues a fresh access + refresh pair. Validation mirrors a real token
 *   server: refresh tokens are single-use (rotation) — every token this
 *   process issues is tracked and rejected on reuse. The app's stub login
 *   mints its first session in-process, so the first well-formed refresh
 *   token a client presents is accepted on trust; from then on only tokens
 *   issued here are valid.
 */
const crypto = require('crypto')

const issuedRefreshTokens = new Set()
const consumedRefreshTokens = new Set()

const REFRESH_TOKEN_SHAPE = /^[A-Za-z0-9._~-]{20,512}$/

function issuePair() {
  const pair = {
    access_token: `mock-access-${crypto.randomUUID()}`,
    refresh_token: `mock-refresh-${crypto.randomUUID()}`,
    token_type: 'Bearer',
    expires_in: 300,
  }
  issuedRefreshTokens.add(pair.refresh_token)
  return pair
}

function handleToken(req, res, body) {
  if (body.grant_type !== 'refresh_token') {
    return res.status(400).jsonp({ error: 'unsupported_grant_type' })
  }
  const refreshToken = body.refresh_token
  const wellFormed = typeof refreshToken === 'string' && REFRESH_TOKEN_SHAPE.test(refreshToken)
  if (!wellFormed || consumedRefreshTokens.has(refreshToken)) {
    return res.status(401).jsonp({ error: 'invalid_grant' })
  }
  issuedRefreshTokens.delete(refreshToken)
  consumedRefreshTokens.add(refreshToken)
  return res.status(200).jsonp(issuePair())
}

// The CLI mounts middlewares ahead of json-server's own body parser, so the
// raw body is read here; if a parsed body is already present, it is used.
function readJsonBody(req, callback) {
  if (req.body && Object.keys(req.body).length > 0) return callback(req.body)
  let raw = ''
  req.on('data', (chunk) => {
    raw += chunk
  })
  req.on('end', () => {
    try {
      callback(JSON.parse(raw || '{}'))
    } catch {
      callback({})
    }
  })
}

module.exports = (req, res, next) => {
  if (req.method === 'POST' && req.path === '/token') {
    return readJsonBody(req, (body) => handleToken(req, res, body))
  }
  next()
}
