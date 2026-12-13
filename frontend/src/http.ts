export async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init)
  if (!response.ok) {
    throw new Error(await errorMessage(response))
  }
  return response.json()
}

async function errorMessage(response: Response): Promise<string> {
  // nginx rejects a too-large upload with its own HTML page, so there is no Problem Details body to read.
  if (response.status === 413) {
    return 'The file is too large.'
  }
  const problem: { detail?: string } | null = await response.json().catch(() => null)
  return problem?.detail ?? `Something went wrong (HTTP ${response.status}).`
}
