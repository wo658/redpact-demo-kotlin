import { createServer } from 'node:http'

const apiKey = process.env.LLM_API_KEY
if (!apiKey) throw new Error('LLM_API_KEY is required')

function reply(response, status, value) {
  response.writeHead(status, { 'Content-Type': 'application/json' })
  response.end(JSON.stringify(value))
}

const server = createServer(async (request, response) => {
  if (request.method === 'GET' && request.url === '/health') {
    return reply(response, 200, { status: 'ok' })
  }
  if (request.method !== 'POST' || request.url !== '/v1/chat/completions') {
    return reply(response, 404, { error: 'Unknown endpoint' })
  }
  if (request.headers.authorization !== `Bearer ${apiKey}`) {
    return reply(response, 401, { error: 'Invalid bearer token' })
  }

  try {
    const chunks = []
    let bytes = 0
    for await (const chunk of request) {
      bytes += chunk.length
      if (bytes > 65536) return reply(response, 413, { error: 'Request too large' })
      chunks.push(chunk)
    }
    const messages = JSON.parse(Buffer.concat(chunks).toString('utf8'))?.messages
    if (!Array.isArray(messages) || messages.length !== 1 ||
        messages[0]?.role !== 'user' || typeof messages[0].content !== 'string') {
      return reply(response, 400, { error: 'Expected one user message' })
    }
    reply(response, 200, {
      choices: [{ message: { role: 'assistant', content: `Echo: ${messages[0].content}` } }],
    })
  } catch {
    reply(response, 400, { error: 'Invalid request' })
  }
})
server.listen(8080, '0.0.0.0')
