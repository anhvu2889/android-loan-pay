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
 *
 * GET /statement/:loanId
 *   Streams a small, valid PDF statement for the loan, with Content-Length
 *   set so the app can render real download progress.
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

function statementPdf(loanId) {
  const text = `LoanPay statement for ${loanId}`
  const stream = `BT /F1 12 Tf 72 720 Td (${text}) Tj ET`
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>',
    `<< /Length ${stream.length} >>\nstream\n${stream}\nendstream`,
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>',
  ]
  let pdf = '%PDF-1.4\n'
  const offsets = []
  objects.forEach((object, index) => {
    offsets.push(pdf.length)
    pdf += `${index + 1} 0 obj\n${object}\nendobj\n`
  })
  const xrefStart = pdf.length
  pdf += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`
  offsets.forEach((offset) => {
    pdf += `${String(offset).padStart(10, '0')} 00000 n \n`
  })
  pdf += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${xrefStart}\n%%EOF\n`
  return Buffer.from(pdf, 'latin1')
}

module.exports = (req, res, next) => {
  if (req.method === 'POST' && req.path === '/token') {
    return readJsonBody(req, (body) => handleToken(req, res, body))
  }
  const statementMatch = req.method === 'GET' && req.path.match(/^\/statement\/([A-Za-z0-9-]{1,64})$/)
  if (statementMatch) {
    const pdf = statementPdf(statementMatch[1])
    res.status(200)
    res.set('Content-Type', 'application/pdf')
    res.set('Content-Length', String(pdf.length))
    return res.end(pdf)
  }
  next()
}
