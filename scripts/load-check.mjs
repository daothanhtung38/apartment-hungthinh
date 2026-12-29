import { cpus, totalmem, platform, release } from 'node:os'
import { writeFile } from 'node:fs/promises'
import { performance } from 'node:perf_hooks'

// Read-only benchmark. Use a dedicated demo/test environment.
const base = process.env.LOAD_BASE_URL || 'http://127.0.0.1:18081'
const path = process.env.LOAD_PATH || '/api/devices?paged=true&size=20&sort=createTime,desc'
const requests = Number(process.env.LOAD_REQUESTS || 200)
const concurrency = Number(process.env.LOAD_CONCURRENCY || 8)
if (!Number.isInteger(requests) || requests < 1 || requests > 10000 || !Number.isInteger(concurrency) || concurrency < 1 || concurrency > 64) throw Error('Invalid bounded load parameters')
let token = process.env.LOAD_TOKEN
if (!token) {
  if (!process.env.LOAD_USERNAME || !process.env.LOAD_PASSWORD) throw Error('Set LOAD_TOKEN or LOAD_USERNAME and LOAD_PASSWORD')
  const response = await fetch(`${base}/api/auth/login`, {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({username:process.env.LOAD_USERNAME,password:process.env.LOAD_PASSWORD})})
  const body = await response.json()
  if (!response.ok || !body.status) throw Error('Benchmark login failed')
  token = body.data.accessToken
}
const durations = [], statuses = {}, failures = []
async function once(record) {
  const start = performance.now()
  try {
    const response = await fetch(`${base}${path}`, {headers:{Authorization:`Bearer ${token}`},signal:AbortSignal.timeout(20000)})
    const body = await response.json()
    if (record) {
      statuses[response.status] = (statuses[response.status] || 0)+1
      if (!response.ok || !body.status) failures.push(response.status)
    }
  } catch { if(record) failures.push('network-or-timeout') }
  if(record) durations.push(performance.now()-start)
}
for(let i=0;i<10;i++) await once(false)
const start = performance.now()
let next = 0
await Promise.all(Array.from({length:concurrency},async()=>{while(next++<requests)await once(true)}))
const elapsed = performance.now()-start
durations.sort((a,b)=>a-b)
const percentile = p => Math.round(durations[Math.min(durations.length-1,Math.ceil(p*durations.length)-1)]*100)/100
const report = {date:new Date().toISOString(),environment:{os:`${platform()} ${release()}`,cpu:cpus()[0]?.model,logicalCpus:cpus().length,memoryGiB:Math.round(totalmem()/2**30),node:process.version},target:{base,path},scenario:{requests,concurrency,warmupRequests:10,dataset:process.env.LOAD_DATASET || 'Specify dataset size'},result:{elapsedMs:Math.round(elapsed),requestsPerSecond:Math.round(requests/(elapsed/1000)*100)/100,p50Ms:percentile(.50),p95Ms:percentile(.95),p99Ms:percentile(.99),errorRate:failures.length/requests,statuses}}
const output = process.env.LOAD_OUTPUT || 'target/load-result.json'
await writeFile(output,JSON.stringify(report,null,2)+'\n')
console.log(JSON.stringify(report,null,2))
if(failures.length)process.exitCode=1
