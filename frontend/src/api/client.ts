import axios from 'axios'

const client = axios.create({
  baseURL: '/api',
})

client.interceptors.request.use((config) => {
  if (!(config.data instanceof FormData)) {
    config.headers['Content-Type'] = 'application/json'
  }
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response) {
      const { status, data } = error.response
      const errorData = data as { error?: string; message?: string }

      if (status === 500) {
        console.error('Server error:', errorData.message)
      }
    }
    return Promise.reject(error)
  },
)

export default client
